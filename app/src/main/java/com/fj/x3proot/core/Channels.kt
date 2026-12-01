package com.fj.lkyrt.core

import android.content.Context

object Channels {

    private const val SP = "lkyrt_store"
    private const val KEY = "channel_pref"

    /** 用户选的通道："" 未选 / "shizuku" / "stellar" */
    fun pref(ctx: Context): String =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun setPref(ctx: Context, v: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putString(KEY, v).apply()
    }

    fun best(ctx: Context): ShellChannel? {
        val p = pref(ctx)
        if (p == "shizuku" && ShizukuShell.alive()) return ShizukuChannel
        if (p == "stellar" && StellarShell.available(ctx) && StellarShell.granted(ctx)) return StellarChannel(ctx)
        if (ShizukuShell.alive()) return ShizukuChannel
        if (StellarShell.available(ctx) && StellarShell.granted(ctx)) return StellarChannel(ctx)
        if (SuShell.probe()) return SuShell
        if (TcpShell.probe()) return TcpShell
        return null
    }

    fun statusText(ctx: Context): String =
        ShizukuShell.status() + " · Stellar " + StellarShell.status(ctx)

    fun hint(ctx: Context): String {
        val sh = ShizukuShell.alive()
        val st = StellarShell.available(ctx) && StellarShell.granted(ctx)
        return when {
            sh && st -> "Shizuku 与 Stellar 都可用"
            sh -> "Shizuku 已就绪"
            st -> "Stellar 已就绪"
            else -> "先选一个通道：Shizuku 或 Stellar"
        }
    }
}

private object ShizukuChannel : ShellChannel {
    override val id = "shizuku"
    override val label = "Shizuku"
    override fun probe(): Boolean = ShizukuShell.alive()
    override fun exec(cmd: String, timeoutSec: Long): ShellResult =
        ShizukuShell.exec(cmd, timeoutSec * 1000L)

    override fun push(dest: String, data: ByteArray): Boolean =
        ShizukuShell.push(dest, data)
}

private class StellarChannel(private val ctx: Context) : ShellChannel {
    override val id = "stellar"
    override val label = "Stellar"
    override fun probe(): Boolean = StellarShell.available(ctx) && StellarShell.granted(ctx)
    override fun exec(cmd: String, timeoutSec: Long): ShellResult =
        StellarShell.exec(ctx, cmd, timeoutSec)
}