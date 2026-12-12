package com.fj.lkyrt.core

import android.content.Context

/**
 * CVE-2026-98260（posix-cpu-timers UAF）通道 —— 老的快速链。
 *
 * 这一条引擎走自己的一套：X3P_* 环境变量 + shark_run.log 输出。
 * 989 引擎对并发 reader 极敏感，所以启动前必须清 trace 实例与单实例守卫。
 */
object Chain98260 {

    const val BIN_PATH = Device.ENGINE_PATH
    private const val TIMEOUT_SEC = 240

    fun readEngine(ctx: Context): ByteArray =
        ctx.assets.open("engine").use { it.readBytes() }

    fun reset(ch: ShellChannel) {
        ch.exec(
            "killall -9 " + Device.ENGINE_NAME + " 2>/dev/null; " +
                "killall -9 " + Chain99491.BIN_NAME + " 2>/dev/null; " +
                "rm -rf /sys/kernel/tracing/instances/rd 2>/dev/null; " +
                "rm -f /data/local/tmp/.w61258-* 2>/dev/null; true",
            20
        )
    }

    fun run(
        ctx: Context,
        ch: ShellChannel,
        beat: (String) -> Unit,
        profile: KernelCompat.Profile
    ): Boolean {
        // 这个引擎是按 6.12.58 编的，常量跟着构建走，换内核不能硬跑
        if (profile.build?.ver != "6.12.58") {
            LogBus.err(
                "[98260] 跳过：这个引擎按 6.12.58 编的，当前内核是 " +
                    (profile.build?.ver ?: profile.raw) + "，常量对不上"
            )
            return false
        }
        if (ch.exec("grep -q '^kernelsu ' /proc/modules 2>/dev/null && echo LIVE", 15)
                .out.contains("LIVE")
        ) {
            LogBus.log("[98260] 内核模块已经在位，跳过")
            return true
        }

        reset(ch)

        if (!Pusher.push(ch, BIN_PATH, readEngine(ctx))) {
            LogBus.err("[98260] 引擎推送失败（通道不稳，重点一次即可）")
            return false
        }
        LogBus.debug("[98260] 引擎就位")

        val env = "export X3P_FILES_DIR=/data/local/tmp " +
            "X3P_KSUD=" + Device.KSUD_PATH + " " +
            "X3P_MANAGER_PKG=" + Device.NOVA_PKG + " " +
            "X3P_KMI=" + profile.kmi + " " +
            "X3P_MODNAME=kernelsu"
        val launch = "cd /data/local/tmp && rm -f " + Device.RUN_LOG + " && " + env + " && " +
            "setsid ./" + Device.ENGINE_NAME + " --auto > " + Device.RUN_LOG +
            " 2>&1 < /dev/null & echo LAUNCHED"
        if (!ch.exec(launch, 30).out.contains("LAUNCHED")) {
            LogBus.err("[98260] 引擎启动失败")
            return false
        }
        LogBus.ok("[98260] 引擎已启动")

        val t0 = System.currentTimeMillis()
        var lastTail = ""
        var lastGrow = t0
        var lastBeat = 0L
        var i = 0
        while (true) {
            i++
            Thread.sleep(1500)
            val tail = ch.exec("tail -3 " + Device.RUN_LOG + " 2>/dev/null", 15).out
            val now = System.currentTimeMillis()
            val el = (now - t0) / 1000
            if (tail.isNotBlank() && tail != lastTail) {
                lastTail = tail
                lastGrow = now
                val last = tail.trim().lines().lastOrNull { it.isNotBlank() } ?: ""
                LogBus.debug("[98260] " + el + "s · " + last.take(110))
            }
            if (tail.contains("MODULE_LOADED") || tail.contains("module kernelsu up")) {
                LogBus.ok("[98260] 模块已加载 ✓")
                return true
            }
            if (tail.contains("no ko available")) {
                LogBus.err("[98260] 引擎没拿到 ksud，重装 Nova 后重试")
                return false
            }
            // 引擎偶尔不打 MODULE_LOADED，但 su 已可用
            if (el >= 10 && i % 3 == 0 && ch.exec("su -c id", 12).out.contains("uid=0")) {
                LogBus.ok("[98260] 检测到 su 可用，判定成功")
                return true
            }
            if (now - lastBeat >= 8000) {
                lastBeat = now
                val idle = (now - lastGrow) / 1000
                val msg = when {
                    idle < 8 -> "已运行 " + el + "s，引擎在正常输出"
                    idle < 25 -> "已运行 " + el + "s，" + idle + "s 没新输出 —— 还在跑"
                    idle < 60 -> "已运行 " + el + "s，仍在跑，先别动"
                    else -> "已运行 " + el + "s，完全没动静 —— 多半卡住了"
                }
                beat(msg)
            }
            if (el > TIMEOUT_SEC) {
                LogBus.err("[98260] " + TIMEOUT_SEC + " 秒无结果，判定失败")
                return false
            }
        }
    }
}