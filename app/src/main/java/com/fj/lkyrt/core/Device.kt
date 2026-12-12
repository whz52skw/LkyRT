package com.fj.lkyrt.core

import java.io.File

object Device {
    /** 引擎文件名（98260 那条链用的，只是文件名，不代表内核要求） */
    const val ENGINE_NAME = "shark_g7dd0640b94c9"
    const val NOVA_PKG = "com.sukisu.nova"
    const val KMI = "android16-6.12"
    const val TMP = "/data/local/tmp"
    const val ENGINE_PATH = "$TMP/$ENGINE_NAME"
    const val KSUD_PATH = "$TMP/.lkyrt_mgr_ksud"
    const val RUN_LOG = "$TMP/shark_run.log"
    const val MODEL = "vivo X300 / PD2509"

    /** 当前内核的识别结果（一次进程内只读一次，换内核要重启 App） */
    @Volatile
    private var cached: KernelCompat.Profile? = null

    fun profile(): KernelCompat.Profile =
        cached ?: KernelCompat.detect().also { cached = it }

    /** App 身份读 /proc/version 会被拦，优先用 uname -r */
    fun kernelVersion(): String {
        try {
            val p = ProcessBuilder("/system/bin/uname", "-r")
                .redirectErrorStream(true).start()
            val s = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            if (s.isNotEmpty()) return s
        } catch (_: Throwable) {
        }
        try {
            val t = File("/proc/version").readText().trim()
            if (t.isNotEmpty()) return t
        } catch (_: Throwable) {
        }
        return System.getProperty("os.version") ?: ""
    }

    /** 老接口保留：判断当前内核是否在已知表里 */
    fun kernelSupported(): Boolean = profile().supported

    fun sysVersion(): String {
        val rel = android.os.Build.VERSION.RELEASE ?: "?"
        val disp = android.os.Build.DISPLAY ?: "?"
        val brand = android.os.Build.BRAND ?: ""
        val prefix = if (brand.contains("vivo", true)) "OriginOS " + rel.split(".")[0] + ".0" else brand
        return prefix + " · Android " + rel + " · " + disp
    }

    fun selinux(): String {
        try {
            val v = java.io.File("/sys/fs/selinux/enforce").readText().trim()
            return if (v == "1") "强制执行 (Enforcing)" else "宽松 (Permissive)"
        } catch (_: Throwable) {
        }
        return try {
            val p = ProcessBuilder("/system/bin/getprop", "ro.boot.selinux").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            when {
                out.contains("enforcing", true) -> "强制执行 (Enforcing)"
                out.contains("permissive", true) -> "宽松 (Permissive)"
                else -> "未知"
            }
        } catch (_: Throwable) {
            "未知"
        }
    }

    fun fingerprint(): String = try {
        android.os.Build.FINGERPRINT ?: "未知"
    } catch (_: Throwable) {
        "未知"
    }
}