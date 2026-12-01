package com.fj.x3proot.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class LogLevel(val tag: String) {
    DEBUG("调试"),
    OK("成功"),
    ERR("错误")
}

data class LogLine(val time: String, val level: LogLevel, val msg: String)

object LogBus {
    private const val MAX_LINES = 2000
    private const val MAX_FILE_BYTES = 512 * 1024L
    private const val KEEP_LINES = 600

    private val _lines = MutableStateFlow<List<LogLine>>(emptyList())
    val lines: StateFlow<List<LogLine>> = _lines
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile
    private var file: File? = null
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "x3p-logio").apply { isDaemon = true }
    }

    @Volatile
    var verbose: Boolean = true

    var glass: Boolean = true

    /** 启动时调用：把上次（哪怕是被内核崩溃带走那次）的日志尾巴读回来 */
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "x3p.log")
        file = f
        try {
            if (f.exists() && f.length() > 0) {
                val all = f.readLines()
                val tail = if (all.size > KEEP_LINES) all.subList(all.size - KEEP_LINES, all.size) else all
                val parsed = tail.mapNotNull { parseLine(it) }
                if (parsed.isNotEmpty()) _lines.value = parsed
                if (f.length() > MAX_FILE_BYTES) {
                    f.writeText(tail.joinToString("\n") + "\n")
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun parseLine(s: String): LogLine? {
        val p = s.split("|", limit = 3)
        if (p.size < 3) return null
        val lv = try {
            LogLevel.valueOf(p[1])
        } catch (_: Throwable) {
            return null
        }
        return LogLine(p[0], lv, p[2])
    }

    fun log(msg: String, level: LogLevel = LogLevel.DEBUG) {
        try {
            Log.d("x3proot", "[" + level.name + "] " + msg)
        } catch (_: Throwable) {
        }
        if (!verbose && level == LogLevel.DEBUG) return
        val line = LogLine(fmt.format(Date()), level, msg)
        val cur = _lines.value
        _lines.value = if (cur.size >= MAX_LINES) cur.drop(cur.size - MAX_LINES + 1) + line else cur + line

        val f = file ?: return
        val rec = line.time + "|" + level.name + "|" + msg.replace('\n', ' ')
        io.execute {
            try {
                if ((f.length() + rec.length) > MAX_FILE_BYTES) {
                    val keep = f.readLines().takeLast(KEEP_LINES)
                    f.writeText(keep.joinToString("\n") + "\n")
                }
                f.appendText(rec + "\n")
            } catch (_: Throwable) {
            }
        }
    }

    fun ok(msg: String) = log(msg, LogLevel.OK)
    fun err(msg: String) = log(msg, LogLevel.ERR)
    fun debug(msg: String) = log(msg, LogLevel.DEBUG)

    fun clear() {
        _lines.value = emptyList()
        val f = file ?: return
        io.execute {
            try {
                f.writeText("")
            } catch (_: Throwable) {
            }
        }
    }

    /** 导出纯文本，供复制/发人 */
    fun dumpText(): String = _lines.value.joinToString("\n") { it.time + " " + it.level.tag + " " + it.msg }
}