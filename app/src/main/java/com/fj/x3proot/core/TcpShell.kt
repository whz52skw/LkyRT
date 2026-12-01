package com.fj.x3proot.core

import java.net.InetSocketAddress
import java.net.Socket

/**
 * 本机 shell 通道：电脑执行一次引导脚本后，手机在 127.0.0.1:5599 常驻一个 shell。
 * 这条通道的身份是 shell(uid 2000)，足够跑漏洞链。
 */
object TcpShell : ShellChannel {
    const val PORT = 5599
    override val id = "tcp"
    override val label = "本机 shell 通道"

    override fun probe(): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", PORT), 800)
            true
        }
    } catch (t: Throwable) {
        false
    }

    override fun exec(cmd: String, timeoutSec: Long): ShellResult {
        return try {
            Socket().use { s ->
                s.soTimeout = (timeoutSec * 1000).toInt()
                val marker = "__X3P_EOF_" + System.nanoTime() + "__"
                val out = s.getOutputStream()
                val inp = s.getInputStream()
                out.write((cmd + "\necho " + marker + "\n").toByteArray())
                out.flush()
                val sb = StringBuilder()
                val buf = ByteArray(8192)
                while (!sb.contains(marker)) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    sb.append(String(buf, 0, n))
                }
                ShellResult(0, sb.toString().substringBefore(marker))
            }
        } catch (t: Throwable) {
            ShellResult(-1, "tcp: " + (t.message ?: t.javaClass.simpleName))
        }
    }
}