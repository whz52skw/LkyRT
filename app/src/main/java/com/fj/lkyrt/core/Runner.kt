package com.fj.lkyrt.core

import android.content.Context
import android.os.SystemClock
import kotlin.concurrent.thread

enum class Stage(val text: String) {
    IDLE("待命"),
    PREFLIGHT("检查环境"),
    PREPARE("准备文件"),
    RUN("运行漏洞链"),
    VERIFY("验证结果"),
    DONE("完成"),
    FAILED("失败")
}

data class Progress(val stage: Stage, val detail: String)

/** 两条漏洞链 */
enum class ChainKind(val id: String, val label: String, val note: String) {
    T98260("c98260", "98260 · 备用", "定时器 UAF，30–90 秒；偶发内核崩溃，崩了要重启再等 90 秒"),
    W61("c99491", "99491 · 主链", "wacom UAF，8–20 秒；加载后用 ksud 补齐初始化，su 与 MT 都可用");

    companion object {
        fun of(id: String?): ChainKind =
            entries.firstOrNull { it.id == id } ?: W61
    }
}

/** 用户选的链路偏好 */
object ChainPref {
    private const val SP = "lkyrt_store"
    private const val KEY = "chain_pref"

    const val AUTO = "auto"

    fun get(ctx: Context): String =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY, AUTO) ?: AUTO

    fun set(ctx: Context, v: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putString(KEY, v).apply()
    }

    /** 按偏好排出尝试顺序：默认先 99491（快且稳），不成再退 98260 */
    fun order(pref: String): List<ChainKind> = when (pref) {
        ChainKind.W61.id -> listOf(ChainKind.W61)
        ChainKind.T98260.id -> listOf(ChainKind.T98260)
        else -> listOf(ChainKind.W61, ChainKind.T98260)
    }
}

object Runner {

    @Volatile
    var running: Boolean = false
        private set

    private fun log(msg: String) = LogBus.log(msg)

    private fun say(msg: String) = LogBus.ok(msg)

    private fun extractKsud(ch: ShellChannel): Boolean {
        val script = """
            P=${'$'}(pm path ${Device.NOVA_PKG} | head -1 | cut -d: -f2)
            if [ -z "${'$'}P" ]; then echo "NO_APK"; exit 11; fi
            S=${'$'}(unzip -l "${'$'}P" | awk '/arm64-v8a.*\.so${'$'}/ {print ${'$'}1" "${'$'}4}' | sort -rn | head -1 | cut -d" " -f2)
            if [ -z "${'$'}S" ]; then echo "NO_SO"; exit 12; fi
            unzip -p "${'$'}P" "${'$'}S" > ${Device.KSUD_PATH} 2>/dev/null || exit 13
            chmod 755 ${Device.KSUD_PATH}
            ls -l ${Device.KSUD_PATH}
        """.trimIndent()
        val r = ch.exec(script, 90)
        val ok = r.out.contains(Device.KSUD_PATH) && !r.out.contains("NO_APK") && !r.out.contains("NO_SO")
        if (ok) say("[ksud] 已从 Nova 抽出") else LogBus.err("[ksud] 抽取失败: " + r.out.trim().take(200))
        return ok
    }

    /**
     * 让 su 真正落地。
     * 之前 shiyue 的教训：只加载内核模块、不跑 ksud install，su 二进制就不会出现，
     * 结果内核模块在位、管理器显示正常，但 shell 里 su 找不到。
     */
    private fun installSu(ch: ShellChannel): Boolean {
        say("[su] 让 su 真正落地")
        // ① 首选：su 已经能用（98260 链路装过、或上一次已装好）
        if (suUsable(ch)) {
            LogBus.debug("[su] su 已经可用 ✓")
            return true
        }

        // ② 从 Nova 安装包里抽 libadbroot（ksud install --libadbroot 需要它）
        val lib = Device.TMP + "/.lkyrt_libadbroot.so"
        ch.exec(
            "P=\$(pm path " + Device.NOVA_PKG + " | head -1 | cut -d: -f2); " +
                "unzip -p \"\$P\" lib/arm64-v8a/libadbroot.so > " + lib + " 2>/dev/null; " +
                "wc -c < " + lib + " 2>/dev/null", 40
        )

        // ③ 让 ksud 自己向内核驱动要一次 root，再跑 late-load 把初始化补齐。
        //    99491 是裸 finit_module 加载 → 模块进 late-load 模式 →
        //    /data/adb/ksud 与 /data/adb/ksu/bin/* 都没落地，su 也就不存在。
        //    ksud late-load 在模块已加载时会跳过 ko 加载，但**一定会**跑
        //    utils::install（复制 ksud、解 12 个内嵌资产、报 manager uid）。
        //    补齐之后 sucompat 的凭据逃逸是完整的，/data/adb 保持出厂 0700 也能用。
        //    注意：脚本里绝不能跑 post-fs-data / services，它们会 fork 常驻进程
        //    占住管道，让 ksud debug su 永远不返回（曾在这里超时 120 秒）。
        say("[su] 用 ksud 向内核驱动借权，跑 late-load 补齐初始化")
        val script = Device.TMP + "/.lkyrt_install.sh"
        val body = "#!/system/bin/sh\n" +
            "K=" + Device.KSUD_PATH + "\n" +
            "echo '--- A: late-load 补齐 ---'\n" +
            "timeout 45 \$K late-load --kmi " + Device.KMI +
            " --allow-shell --package-name " + Device.NOVA_PKG + " 2>&1 | tail -8\n" +
            "echo '--- B: 复查 ---'\n" +
            "ls -ld /data/adb 2>&1\n" +
            "ls -l /data/adb/ksud 2>&1\n" +
            "ls /data/adb/ksu/bin/ 2>&1 | tr '\\n' ' '\n" +
            "echo\n" +
            "echo LKYRT_INSTALL_DONE\n"
        Pusher.push(ch, script, body.toByteArray(), 8000)
        ch.exec("chmod 755 " + script, 15)
        val r = ch.exec(
            // -g（--global-mnt）切到全局挂载命名空间，让 install 写出的东西
            // 对所有进程可见。
            "printf 'sh " + script + "\\n' | " + Device.KSUD_PATH + " debug su -g 2>&1 | tail -25", 120
        )
        r.out.lineSequence().filter { it.isNotBlank() }.forEach {
            LogBus.debug("[su] " + it.trim().take(180))
        }
        Thread.sleep(2000)
        if (suUsable(ch)) {
            LogBus.debug("[su] su 可用 ✓（late-load 补齐成功，/data/adb 保持出厂权限）")
            return true
        }

        // ④ 兜底：late-load 没补齐时，才动 /data/adb 的权限。
        //    sucompat 把 execve("/system/bin/su") 改写成 "/data/adb/ksud"，
        //    而 /data/adb 出厂是 0700 root:root，普通进程连 traverse 都不行，
        //    内核在 path lookup 阶段就返回 EACCES（表现是 "can't execute: Permission denied"）。
        //    真机 A/B 实测：700 必失败、711 立刻成功。
        //    711 = 只给 traverse，不给列目录；子项仍是 0700/0755，暴露面只有目录名。
        //    —— 这是权宜计，正常情况下走不到这里。
        LogBus.err("[su] late-load 没补齐，回退到放宽 /data/adb（711，只给 traverse）")
        val fb = Device.TMP + "/.lkyrt_install_fb.sh"
        val body2 = "#!/system/bin/sh\n" +
            "K=" + Device.KSUD_PATH + "\n" +
            "chmod 711 /data/adb 2>/dev/null\n" +
            "chmod 755 /data/adb/ksud 2>/dev/null\n" +
            "if [ ! -x /data/adb/ksud ]; then timeout 40 \$K install 2>&1 | tail -3; fi\n" +
            "echo LKYRT_FALLBACK_DONE\n"
        Pusher.push(ch, fb, body2.toByteArray(), 8000)
        ch.exec("chmod 755 " + fb, 15)
        val r2 = ch.exec(
            "printf 'sh " + fb + "\\n' | " + Device.KSUD_PATH + " debug su -g 2>&1 | tail -10", 120
        )
        r2.out.lineSequence().filter { it.isNotBlank() }.forEach {
            LogBus.debug("[su] " + it.trim().take(180))
        }
        Thread.sleep(1500)
        if (suUsable(ch)) {
            LogBus.debug("[su] su 可用 ✓（兜底路径）")
            return true
        }

        // ⑤ 还不行就打印现场，方便判断是"幽灵文件"还是"根本没装"
        val diag = ch.exec(
            "ls -l /system/bin/su 2>&1; echo ---; od -An -tx1 -N4 /system/bin/su 2>&1; echo ---; " +
                "ls -l /data/adb/ksu/bin/su 2>&1; echo ---; " +
                "/data/adb/ksu/bin/su -c id 2>&1 | head -1", 25
        )
        LogBus.err("[su] su 仍不可用，现场: " + diag.out.trim().replace("\n", " | ").take(240))
        return false
    }

    /** su 是不是真的能用 —— 必须真跑出一条 uid=0，文件存在不算 */
    private fun suUsable(ch: ShellChannel): Boolean =
        ch.exec("su -c id 2>&1", 20).out.contains("uid=0")

    private fun postInstall(
        ctx: Context,
        ch: ShellChannel,
        used: ChainKind,
        onProgress: (Progress) -> Unit
    ): Boolean {
        onProgress(Progress(Stage.VERIFY, "让 su 落地 …"))
        say("[step 6/8] 让 su 真正落地（ksud install）")
        val installed = installSu(ch)

        onProgress(Progress(Stage.VERIFY, "初始化管理器 …"))
        say("[step 7/8] 初始化管理器（ksud）")
        LogBus.debug("[ksud] 执行 post-fs-data")
        val pfdDone = java.util.concurrent.atomic.AtomicBoolean(false)
        val pfd = thread(name = "ksud-pfd") {
            try {
                ch.exec("su -c '/data/adb/ksud post-fs-data' 2>&1 | tail -3", 120)
            } catch (_: Throwable) {
            } finally {
                pfdDone.set(true)
            }
        }
        var waited = 0
        while (!pfdDone.get() && waited < 90) {
            Thread.sleep(2000)
            waited += 2
            if (waited % 10 == 0) {
                say("[ksud] 正在初始化管理器（已 " + waited + "s），正常 10–40 秒，别动、别退出")
                onProgress(Progress(Stage.VERIFY, "初始化 ksud 已 " + waited + "s …"))
            }
        }
        if (!pfdDone.get()) say("[ksud] post-fs-data 90 秒没返回，继续往下走（不影响 root）")
        else say("[ksud] post-fs-data 完成 ✓")
        pfd.join(2000)

        LogBus.debug("[ksud] 拉起 services 守护")
        ch.exec("su -c 'setsid /data/adb/ksud services >/dev/null 2>&1 &' 2>&1", 10)
        Thread.sleep(1500)

        onProgress(Progress(Stage.VERIFY, "验证 root …"))
        say("[step 8/8] 验证 su 并拉起 Nova")
        say("[verify] 正在验证 su …")
        var gotRoot = false
        for (i in 1..20) {
            if (ch.exec("su -c id", 20).out.contains("uid=0")) {
                gotRoot = true
                break
            }
            Thread.sleep(1000)
        }
        if (!gotRoot) {
            LogBus.err(
                "[verify] 模块在位但 su 还调不动" +
                    if (installed) "" else "（ksud 没装成功，先重装 Nova 管理器再试）"
            )
            if (used == ChainKind.W61) {
                LogBus.err(
                    "[verify] 说明：99491 这条链是裸 init_module 加载模块，只能拿到内核态 root" +
                        "（Nova 能授权、管理器能工作），它建不出 /system/bin/su 这个命令行入口。" +
                        "想让 MT 管理器里的 su 能用，请重启手机后改用「98260 · 完整」那条链。"
                )
            }
            return false
        }
        say("[ok] su 可用，root 到手 ✓")

        say("[nova] 关闭后台残留的 Nova …")
        ch.exec("am force-stop " + Device.NOVA_PKG, 15)
        Thread.sleep(1500)
        say("[nova] 重新打开 Nova …")
        if (!Apps.launch(ctx, Device.NOVA_PKG)) {
            ch.exec("monkey -p " + Device.NOVA_PKG + " -c android.intent.category.LAUNCHER 1", 20)
        }
        say("[ok] 已拉起 Nova，全程完成")
        return true
    }

    /**
     * 软重启框架：只重启 zygote / system_server，内核模块不受影响。
     * 这是让 Zygisk / LSPosed 模块在「临时 root」下生效的唯一办法 ——
     * 硬重启会丢掉临时 root，软重启不会。
     */
    fun softReboot(ch: ShellChannel) {
        LogBus.ok("[soft] 正在软重启框架（root 会保留，Zygisk / LSPosed 随后生效）…")
        val a = ch.exec("su -c 'ksud soft-reboot' 2>&1", 30)
        if (!a.out.contains("uid=0")) LogBus.debug("[soft] ksud soft-reboot: " + a.out.trim().take(160))
        if (!a.ok || a.out.contains("not found")) {
            LogBus.debug("[soft] 换用 setprop ctl.restart zygote")
            ch.exec("su -c 'setprop ctl.restart zygote' 2>&1", 30)
        }
        LogBus.ok("[soft] 已发出软重启指令，屏幕会黑一下，等 20–40 秒框架起来后模块就生效了")
    }

    /** 清掉「本次开机只能试一次」的锁，让用户不用重启就能再试一遍（有二次 plant 崩溃风险） */
    fun clearRetryLock(ch: ShellChannel) {
        val r = ch.exec(
            "su -c 'rm -f " + Chain99491.MARK_PREFIX + "*; " +
                "killall -9 lkyrt_w61 shark_g7dd 2>/dev/null; " +
                "rm -rf /sys/kernel/tracing/instances/rd 2>/dev/null; echo LKYRT_LOCK_CLEARED' 2>&1", 30
        )
        if (r.out.contains("LKYRT_LOCK_CLEARED")) {
            LogBus.ok("[retry] 已清掉一次性锁与残留进程，可以再点一次「开始提权」（注意：同一开机二次触发有崩溃风险）")
        } else {
            LogBus.err("[retry] 清除失败，需要 root 权限：" + r.out.trim().take(120))
        }
    }

    fun start(
        ctx: Context,
        channel: ShellChannel,
        pref: String,
        onProgress: (Progress) -> Unit,
        onFinish: (Boolean, String) -> Unit
    ) {
        if (running) {
            onFinish(false, "已在运行中")
            return
        }
        running = true
        HistoryStore.setInflight(ctx, System.currentTimeMillis())
        RootService.start(ctx, "提权进行中", "准备中 …")
        val t0 = System.currentTimeMillis()
        thread(name = "lkyrt-runner") {
            var ok = false
            var reason = "运行中断"
            try {
                say("[step 1/8] 检查开机时间")
                var upSec = SystemClock.elapsedRealtime() / 1000
                if (upSec < 90) {
                    say("[boot] 开机 " + upSec + "s，还差 " + (90 - upSec) + "s（自动等，不用管）")
                    var lastReport = upSec
                    while (upSec < 90) {
                        onProgress(Progress(Stage.PREFLIGHT, "开机 " + upSec + "s，等满 90 秒自动开始"))
                        RootService.update("开机 " + upSec + "s，还有 " + maxOf(0L, 90 - upSec) + " 秒自动开始")
                        Thread.sleep(1000)
                        upSec = SystemClock.elapsedRealtime() / 1000
                        if (upSec - lastReport >= 10) {
                            lastReport = upSec
                            if (upSec < 90) say("[boot] 开机 " + upSec + "s，还差 " + (90 - upSec) + "s（自动等待中）")
                        }
                    }
                    say("[boot] 开机已满 90 秒，开始执行")
                } else {
                    log("[boot] 开机 " + upSec + "s ✓")
                }

                onProgress(Progress(Stage.PREFLIGHT, "检查内核 …"))
                say("[step 2/8] 检查内核版本")
                if (!Device.kernelMatches()) {
                    reason = "内核不匹配：本 App 只服务 X300 / " + Device.EXPECT_KERNEL + "（不用重启）"
                    throw IllegalStateException(reason)
                }
                say("[pre] 内核匹配 ✓")

                say("[step 3/8] 检查当前状态")
                if (channel.exec("su -c id", 20).out.contains("uid=0")) {
                    say("[pre] 已经是 root 状态，不用再跑漏洞链")
                    onProgress(Progress(Stage.DONE, "已 root"))
                    ok = true
                    reason = "已 root"
                    return@thread
                }
                val parked = channel.exec("ps -A 2>/dev/null | grep -c '[s]hark_g7dd\\|[l]kyrt_w61'", 20)
                    .out.trim()
                if ((parked.toIntOrNull() ?: 0) > 0) {
                    reason = "检测到上次驻留的引擎，必须先重启手机再来"
                    throw IllegalStateException(reason)
                }
                log("[pre] 没有残留引擎 ✓")

                onProgress(Progress(Stage.PREPARE, "抽取 ksud …"))
                say("[step 4/8] 从 Nova 里抽 ksud")
                if (!extractKsud(channel)) {
                    reason = "抽取 ksud 失败：Nova 装了吗？重装 Nova 再试，不用重启"
                    throw IllegalStateException(reason)
                }

                // ---------- 跑漏洞链 ----------
                val plan = ChainPref.order(pref)
                say("[step 5/8] 运行漏洞链（计划 " + plan.size + " 条：" +
                    plan.joinToString(" → ") { it.label } + "）")
                var moduleLive = false
                var lastErr = ""
                var usedChain = plan.first()
                for ((idx, kind) in plan.withIndex()) {
                    if (idx > 0) say("[chain] 上一条没成功，自动换 " + kind.label + "（" + kind.note + "）")
                    else say("[chain] 开始 " + kind.label + "（" + kind.note + "）")
                    onProgress(Progress(Stage.RUN, kind.label + " 进行中 …"))
                    val beat: (String) -> Unit = { m ->
                        say("[" + kind.id + "] " + m)
                        onProgress(Progress(Stage.RUN, kind.label + " · " + m))
                    }
                    val r = try {
                        when (kind) {
                            ChainKind.W61 -> Chain99491.run(ctx, channel, beat)
                            ChainKind.T98260 -> Chain98260.run(ctx, channel, beat)
                        }
                    } catch (t: Throwable) {
                        LogBus.err("[" + kind.id + "] 异常：" + (t.message ?: t.javaClass.simpleName))
                        false
                    }
                    if (r) {
                        moduleLive = true
                        usedChain = kind
                        if (kind == ChainKind.W61) Chain99491.cleanup(channel)
                        break
                    }
                    lastErr = kind.label + " 未成功"
                }
                if (!moduleLive) {
                    reason = "两条漏洞链都没成功（" + lastErr + "）。换一条链重试请直接重开 App；" +
                        "如果已经试过两条，建议重启手机后再来"
                    throw IllegalStateException(reason)
                }
                say("[chain] 内核模块已就位 ✓")

                // ---------- 收尾 ----------
                if (!postInstall(ctx, channel, usedChain, onProgress)) {
                    reason = if (usedChain == ChainKind.W61)
                        "99491 只给内核态 root，命令行 su 建不出来：重启手机后改用「98260 · 完整」"
                    else
                        "模块已加载但 su 没起来：先在 Nova 里确认管理器状态，再重启手机重试"
                    throw IllegalStateException(reason)
                }
                onProgress(Progress(Stage.DONE, "完成，Nova 已拉起"))
                ok = true
                reason = "成功"
            } catch (t: Throwable) {
                reason = t.message ?: t.javaClass.simpleName
                LogBus.err("[fail] " + reason)
                onProgress(Progress(Stage.FAILED, reason))
            } finally {
                running = false
                HistoryStore.clearInflight(ctx)
                RootService.stop(ctx)
                try {
                    HistoryStore.add(
                        ctx,
                        RunRecord(
                            ts = System.currentTimeMillis(),
                            ok = ok,
                            reason = reason,
                            elapsedMs = System.currentTimeMillis() - t0
                        )
                    )
                } catch (_: Throwable) {
                }
                onFinish(ok, reason)
            }
        }
    }
}