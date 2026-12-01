package com.fj.x3proot.core

import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ShellResult(val code: Int, val out: String) {
    val ok: Boolean get() = code == 0
}

interface ShellChannel {
    val id: String
    val label: String
    fun probe(): Boolean
    fun exec(cmd: String, timeoutSec: Long = 60): ShellResult

    /** 直接把字节写进目标文件（走进程 stdin，比 base64 分块快且不易失败）。不支持就返回 false */
    fun push(dest: String, data: ByteArray): Boolean = false
}

fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

fun runProcess(argv: Array<String>, timeoutSec: Long): ShellResult {
    return try {
        val pb = ProcessBuilder(*argv)
        pb.redirectErrorStream(true)
        val p = pb.start()
        val sb = StringBuilder()
        val t = Thread {
            try {
                BufferedReader(InputStreamReader(p.inputStream)).use { r ->
                    var line = r.readLine()
                    while (line != null) {
                        sb.append(line).append('\n')
                        line = r.readLine()
                    }
                }
            } catch (_: Throwable) {
            }
        }
        t.isDaemon = true
        t.start()
        val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!done) {
            p.destroyForcibly()
            t.join(1000)
            return ShellResult(-1, sb.toString() + "\n[timeout ${timeoutSec}s]")
        }
        t.join(2000)
        ShellResult(p.exitValue(), sb.toString())
    } catch (e: Throwable) {
        ShellResult(-2, "exception: " + (e.message ?: e.javaClass.simpleName))
    }
}

/** 以 App 自身身份执行（uid = u0_aXXX） */
object AppShell : ShellChannel {
    override val id = "app"
    override val label = "App 本进程"
    override fun probe() = true
    override fun exec(cmd: String, timeoutSec: Long) =
        runProcess(arrayOf("/system/bin/sh", "-c", cmd), timeoutSec)
}

/** 已 root 时经 su 执行 */
object SuShell : ShellChannel {
    override val id = "su"
    override val label = "su (已 root)"
    override fun probe(): Boolean {
        val r = runProcess(arrayOf("/system/bin/sh", "-c", "su -c id 2>/dev/null"), 12)
        return r.out.contains("uid=0")
    }
    override fun exec(cmd: String, timeoutSec: Long) =
        runProcess(arrayOf("/system/bin/sh", "-c", "su -c " + shQuote(cmd)), timeoutSec)
}