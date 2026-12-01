package com.fj.x3proot.core

import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku

object ShizukuShell {

    private val main = Handler(Looper.getMainLooper())

    const val PKG = "moe.shizuku.privileged.api"

    fun available(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun granted(): Boolean = try {
        val r = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        if (!r) { /* probe: 静默 */ }
        r
    } catch (t: Throwable) {
        /* probe: 静默 */
        try {
            val c = AppCtx.ctx
            if (c != null &&
                c.checkSelfPermission("moe.shizuku.manager.permission.API_V23") ==
                PackageManager.PERMISSION_GRANTED
            ) {
                /* probe: 静默 */
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun version(): String = try {
        "v" + Shizuku.getVersion()
    } catch (_: Throwable) {
        "?"
    }

    /** 必须在主线程调用 requestPermission，且监听器要先挂上 */
    fun request(cb: (Boolean) -> Unit) {
        if (!available()) {
            cb(false)
            return
        }
        if (granted()) {
            cb(true)
            return
        }
        try {
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    try {
                        Shizuku.removeRequestPermissionResultListener(this)
                    } catch (_: Throwable) {
                    }
                    cb(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            main.post {
                try {
                    Shizuku.requestPermission(1)
                } catch (_: Throwable) {
                    cb(false)
                }
            }
        } catch (_: Throwable) {
            cb(false)
        }
    }

    @Volatile private var aliveAt = 0L
    @Volatile private var aliveVal = false

    /** 真存活检测：真跑一条命令，避免 pingBinder 在服务已死时误报就绪（10 秒缓存） */
    fun alive(): Boolean {
        val now = System.currentTimeMillis()
        if (now - aliveAt < 10_000L) return aliveVal
        val v = try {
            available() && exec("echo x3p", 6_000L).out.contains("x3p")
        } catch (t: Throwable) {
            false
        }
        aliveVal = v
        aliveAt = now
        return v
    }

    fun status(): String = when {
        !available() -> "Shizuku 未运行"
        !granted() -> "Shizuku 未授权"
        alive() -> "Shizuku 已授权"
        else -> "Shizuku 无响应（服务已停）"
    }

    fun open(ctx: android.content.Context) {
        Apps.launch(ctx, "moe.shizuku.privileged.api")
    }

    private fun startProcess(cmd: String): Process? = try {
        val m = Class.forName("rikka.shizuku.Shizuku")
            .getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            .apply { isAccessible = true }
        m.invoke(
            null,
            arrayOf("/system/bin/sh", "-c", cmd),
            null,
            "/data/local/tmp"
        ) as rikka.shizuku.ShizukuRemoteProcess
    } catch (_: Throwable) {
        null
    }

    private fun reader(src: java.io.InputStream, sb: StringBuilder, lock: Any) = Thread {
        try {
            src.bufferedReader().use { r ->
                val buf = CharArray(4096)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    synchronized(lock) { sb.append(buf, 0, n) }
                }
            }
        } catch (_: Throwable) {
        }
    }.apply { isDaemon = true }

    /** 直接把字节灌进 stdin：cat > dest，写完核对大小 */
    fun push(dest: String, data: ByteArray): Boolean {
        val p = startProcess("cat > '" + dest + "' && chmod 755 '" + dest + "' && wc -c < '" + dest + "'") ?: return false
        return try {
            p.outputStream.use {
                it.write(data)
                it.flush()
            }
            val sb = StringBuilder()
            val lock = Any()
            val tOut = reader(p.inputStream, sb, lock).also { it.start() }
            var exitCode = -1
            var finished = false
            val deadline = System.currentTimeMillis() + 90_000L
            while (System.currentTimeMillis() < deadline) {
                try {
                    exitCode = p.exitValue()
                    finished = true
                    break
                } catch (_: Throwable) {
                    Thread.sleep(30)
                }
            }
            if (!finished) {
                try {
                    p.destroy()
                } catch (_: Throwable) {
                }
            }
            tOut.join(1500)
            val text = synchronized(lock) { sb.toString() }
            val n = text.filter { it in '0'..'9' }.trim().toLongOrNull() ?: -1L
            exitCode == 0 && n == data.size.toLong()
        } catch (t: Throwable) {
            false
        }
    }

    fun exec(cmd: String, timeoutMs: Long = 60_000L): ShellResult {
        val t0 = System.currentTimeMillis()
        return try {
            val p = startProcess(cmd) ?: return ShellResult(-1, "Shizuku 未运行")
            val sb = StringBuilder()
            val lock = Any()
            // 关键：不能同步 readText()。后台子进程会一直占着管道，readText 永远等不到 EOF，
            // 现象就是「日志停在上一步不动，但 su 和管理器都正常」。
            val tOut = reader(p.inputStream, sb, lock).also { it.start() }
            val tErr = reader(p.errorStream, sb, lock).also { it.start() }

            var exitCode = -1
            var finished = false
            val deadline = t0 + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                try {
                    exitCode = p.exitValue()
                    finished = true
                    break
                } catch (_: Throwable) {
                    Thread.sleep(30)
                }
            }
            if (finished) {
                tOut.join(1200)
                tErr.join(400)
            } else {
                try {
                    p.destroy()
                } catch (_: Throwable) {
                }
                tOut.join(300)
                tErr.join(200)
            }
            val text = synchronized(lock) { sb.toString() }
            if (!finished) ShellResult(-1, text.ifBlank { "超时" }) else ShellResult(exitCode, text)
        } catch (t: Throwable) {
            ShellResult(-1, "Shizuku 执行失败: " + t.javaClass.simpleName + " " + t.message)
        }
    }
}
