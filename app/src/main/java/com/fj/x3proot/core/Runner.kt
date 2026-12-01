package com.fj.x3proot.core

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

object Runner {

    @Volatile
    var running: Boolean = false
        private set

    /** 普通信息 */
    private fun log(msg: String) = LogBus.log(msg)

    /** 重点信息（成功色） */
    private fun say(msg: String) {
        LogBus.ok(msg)
    }

    fun readEngine(ctx: Context): ByteArray =
        ctx.assets.open("engine").use { it.readBytes() }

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

    fun start(
        ctx: Context,
        channel: ShellChannel,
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
        thread(name = "x3p-runner") {
            var ok = false
            var reason = "运行中断"
            try {
                say("[step 1/6] 检查开机时间")
                var upSec = SystemClock.elapsedRealtime() / 1000
                if (upSec < 90) {
                    say("[boot] 开机 " + upSec + "s，还差 " + (90 - upSec) + "s 才能提权（不用重启，自动等）")
                    var lastReport = upSec
                    while (upSec < 90) {
                        onProgress(Progress(Stage.PREFLIGHT, "开机 " + upSec + "s，等满 90 秒自动开始（还剩 " + (90 - upSec) + "s）"))
                        RootService.update("开机 " + upSec + "s，还有 " + maxOf(0L, 90 - upSec) + " 秒自动开始")
                        Thread.sleep(1000)
                        upSec = SystemClock.elapsedRealtime() / 1000
                        if (upSec - lastReport >= 10) {
                            lastReport = upSec
                            if (upSec < 90) {
                                say("[boot] 开机 " + upSec + "s，还差 " + (90 - upSec) + "s（自动等待中，不用管）")
                            }
                        }
                    }
                    say("[boot] 开机已满 90 秒，开始执行")
                } else {
                    log("[boot] 开机 " + upSec + "s ✓")
                }

                onProgress(Progress(Stage.PREFLIGHT, "检查内核 …"))
                say("[step 2/6] 检查内核版本")
                if (!Device.kernelMatches()) {
                    reason = "内核不匹配：本 App 只服务 X300 / " + Device.EXPECT_KERNEL + "（不用重启，装错机型了）"
                    throw IllegalStateException(reason)
                }
                say("[pre] 内核匹配 ✓")

                if (channel.exec("su -c id", 20).out.contains("uid=0")) {
                    say("[pre] 已经是 root 状态，本次不用再跑漏洞链")
                    onProgress(Progress(Stage.DONE, "已 root"))
                    ok = true
                    reason = "已 root"
                    return@thread
                }

                val parked = channel.exec("ps -A 2>/dev/null | grep -c '[s]hark_g7dd'", 20).out.trim()
                if ((parked.toIntOrNull() ?: 0) > 0) {
                    reason = "检测到上次驻留的引擎，必须先重启手机再来（重启后不用做别的，直接点提权）"
                    throw IllegalStateException(reason)
                }
                log("[pre] 没有残留引擎 ✓")

                onProgress(Progress(Stage.PREPARE, "推送引擎 …"))
                say("[step 3/6] 推送引擎到手机")
                if (!Pusher.push(channel, Device.ENGINE_PATH, readEngine(ctx))) {
                    reason = "引擎推送失败（通道不稳，重新点一次即可，不用重启）"
                    throw IllegalStateException(reason)
                }
                say("[prep] 引擎就位")

                channel.exec("rm -rf /sys/kernel/tracing/instances/rd 2>/dev/null; rm -f /data/local/tmp/.w61258-* 2>/dev/null; true", 20)
                log("[prep] 已清理 trace 实例与旧锁")

                say("[step 4/6] 从 Nova 里抽 ksud")
                if (!extractKsud(channel)) {
                    reason = "抽取 ksud 失败：Nova 是否已安装？重装 Nova 再试，不用重启"
                    throw IllegalStateException(reason)
                }

                onProgress(Progress(Stage.RUN, "启动漏洞链 …"))
                say("[step 5/6] 启动漏洞链（这一步最慢，正常要 30–90 秒，期间没输出是正常的）")
                val env = "export X3P_FILES_DIR=/data/local/tmp " +
                        "X3P_KSUD=" + Device.KSUD_PATH + " " +
                        "X3P_MANAGER_PKG=" + Device.NOVA_PKG + " " +
                        "X3P_KMI=" + Device.KMI + " " +
                        "X3P_MODNAME=kernelsu"
                val launch = "cd /data/local/tmp && rm -f " + Device.RUN_LOG + " && " + env + " && " +
                        "setsid ./" + Device.ENGINE_NAME + " --auto > " + Device.RUN_LOG + " 2>&1 < /dev/null & echo LAUNCHED"
                val lr = channel.exec(launch, 30)
                if (!lr.out.contains("LAUNCHED")) {
                    reason = "引擎启动失败: " + lr.out.trim().take(160)
                    throw IllegalStateException(reason)
                }
                say("[run] 引擎已启动，开始等待结果 …")

                var seen = false
                var lastTail = ""
                var lastGrow = System.currentTimeMillis()
                var lastBeat = 0L
                val runStart = System.currentTimeMillis()
                for (i in 1..160) {
                    Thread.sleep(1500)
                    val tail = channel.exec("tail -3 " + Device.RUN_LOG + " 2>/dev/null", 15).out
                    val now = System.currentTimeMillis()
                    val elapsed = (now - runStart) / 1000
                    if (tail.isNotBlank() && tail != lastTail) {
                        lastTail = tail
                        lastGrow = now
                        val last = tail.trim().lines().lastOrNull { it.isNotBlank() } ?: ""
                        LogBus.debug("[run] " + elapsed + "s · " + last.take(110))
                        onProgress(Progress(Stage.RUN, elapsed.toString() + "s · " + last.take(80)))
                    }
                    if (tail.contains("MODULE_LOADED") || tail.contains("module kernelsu up")) {
                        seen = true
                        break
                    }
                    if (tail.contains("no ko available")) {
                        reason = "引擎没拿到 ksud（环境缺失），重装 Nova 后重试，不用重启"
                        throw IllegalStateException(reason)
                    }
                    // 引擎有时不会打印 MODULE_LOADED 标记，但 su 已经可用；每轮顺便验一次，拿到 root 就收工
                    if (elapsed >= 10 && i % 3 == 0 &&
                        channel.exec("su -c id", 12).out.contains("uid=0")
                    ) {
                        say("[run] 检测到 su 已可用（引擎其实已经成功），直接收尾")
                        seen = true
                        break
                    }
                    if (now - lastBeat >= 8000) {
                        lastBeat = now
                        val idle = (now - lastGrow) / 1000
                        val msg = when {
                            idle < 8 -> "[run] 已运行 " + elapsed + "s，引擎正在输出，正常"
                            idle < 25 -> "[run] 已运行 " + elapsed + "s，" + idle + "s 没有新输出 —— 还在跑，继续等"
                            idle < 60 -> "[run] 已运行 " + elapsed + "s，" + idle + "s 没有新输出 —— 仍在跑，先别动"
                            else -> "[run] 已运行 " + elapsed + "s，" + idle + "s 完全没动静 —— 大概率卡住，再等一会儿还没结果就建议重启"
                        }
                        say(msg)
                        onProgress(Progress(Stage.RUN, msg.removePrefix("[run] ")))
                    }
                }
                if (!seen) {
                    reason = "引擎 240 秒没出结果（卡住了），请重启手机后再试一次"
                    throw IllegalStateException(reason)
                }
                say("[run] 模块已加载 ✓")

                onProgress(Progress(Stage.VERIFY, "初始化 ksud …"))
                say("[step 6/6] 初始化管理器（ksud）")
                LogBus.debug("[ksud] 执行 post-fs-data")
                // 这条命令实测要 10–40 秒，且期间没有任何输出 → 放到后台线程跑，主线程每 5 秒报一次进度
                val pfdDone = java.util.concurrent.atomic.AtomicBoolean(false)
                val pfd = thread(name = "ksud-pfd") {
                    try {
                        channel.exec("su -c '/data/adb/ksud post-fs-data' 2>&1 | tail -3", 120)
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
                        say("[ksud] 正在初始化管理器（已 " + waited + "s），这一步正常要 10–40 秒，别动、别退出")
                        onProgress(Progress(Stage.VERIFY, "初始化 ksud 已 " + waited + "s …"))
                    }
                }
                if (!pfdDone.get()) {
                    say("[ksud] post-fs-data 90 秒还没返回，继续往下走（不影响 root）")
                } else {
                    say("[ksud] post-fs-data 完成 ✓")
                }
                pfd.join(2000)
                LogBus.debug("[ksud] 拉起 services 守护")
                channel.exec("su -c 'setsid /data/adb/ksud services >/dev/null 2>&1 &' 2>&1", 10)
                Thread.sleep(2000)
                onProgress(Progress(Stage.VERIFY, "验证 root …"))
                say("[verify] 正在验证 su …")
                var gotRoot = false
                for (i in 1..20) {
                    if (channel.exec("su -c id", 20).out.contains("uid=0")) {
                        gotRoot = true
                        break
                    }
                    Thread.sleep(1000)
                }
                if (!gotRoot) {
                    reason = "模块已加载但 su 不可用，重启手机后再试一次"
                    throw IllegalStateException(reason)
                }
                say("[ok] su 可用，root 到手 ✓")

                // 先把后台残留的 Nova 杀掉再重开：否则会直接回到旧进程，界面显示「未安装」
                say("[nova] 关闭后台残留的 Nova …")
                channel.exec("am force-stop " + Device.NOVA_PKG, 15)
                Thread.sleep(1500)
                say("[nova] 重新打开 Nova …")
                val opened = Apps.launch(ctx, Device.NOVA_PKG)
                if (!opened) {
                    channel.exec("monkey -p " + Device.NOVA_PKG + " -c android.intent.category.LAUNCHER 1", 20)
                }
                say("[ok] 已拉起 Nova，全程完成")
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