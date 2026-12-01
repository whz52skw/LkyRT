package com.fj.x3proot.core

import java.io.File

object Device {
    const val EXPECT_KERNEL = "6.12.58-android16-6-g7dd0640b94c9"
    const val ENGINE_NAME = "shark_g7dd0640b94c9"
    const val NOVA_PKG = "com.sukisu.nova"
    const val KMI = "android16-6.12"
    const val TMP = "/data/local/tmp"
    const val ENGINE_PATH = "$TMP/$ENGINE_NAME"
    const val KSUD_PATH = "$TMP/.x3p_mgr_ksud"
    const val RUN_LOG = "$TMP/shark_run.log"
    const val MODEL = "vivo X300 / PD2509"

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

    fun kernelMatches(): Boolean = kernelVersion().contains(EXPECT_KERNEL)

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