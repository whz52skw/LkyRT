package com.fj.lkyrt.core

import android.content.Context
import android.os.SystemClock
import java.io.File

/**
 * root 状态与"用了哪条链"的记录。
 *
 * 为什么不能直接 `su -c id`：
 *  KernelSU 的 sucompat 只对**被授权的 uid** 改写 /system/bin/su。
 *  实测本 App（u0_a384）在 untrusted_app / runas_app 域下：
 *    - `ls /system/bin/su` → No such file
 *    - `cat /proc/modules`  → Permission denied
 *    - `ls /data/adb/ksud`  → Permission denied（0711 也没用，SELinux 拦）
 *  也就是说，没通道的时候 App **真的看不到**任何 root 痕迹。
 *
 * 所以用两个来源判断：
 *  1) 有通道（uid 2000，被 allow_shell=1 放行）→ 真跑一次 `su -c id`，最准；
 *  2) 没通道 → 看 root 自己留下的时间戳文件（提权成功时由 root 写入），
 *     uptime 比它小就说明重启过，临时 root 已失效。
 */
object RootState {

    private const val SP = "lkyrt_store"
    private const val KEY_CHAIN = "last_chain"
    private const val KEY_AT = "last_chain_at"
    private const val STAMP = "root_stamp"

    enum class State { ACTIVE, DEAD, UNKNOWN }

    /** 本次进程内跑成功的链；进程一死就没了，所以"本次"天然准确 */
    @Volatile
    var sessionChain: String? = null
        private set

    fun markSession(label: String) {
        sessionChain = label
    }

    /** 真检测：借通道跑一次 su（通道没有就返回 false，别当结论） */
    fun check(channel: ShellChannel?): Boolean {
        if (channel == null) return false
        return try {
            channel.exec("su -c id", 10).out.contains("uid=0")
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 面板判断：
     *  有通道 → 以 `su -c id` 为准（uid 2000 一定被放行，假不了）
     *  没通道 → 看 root 留下的戳；戳在=还活着，没戳=不知道
     */
    fun probe(ctx: Context, channel: ShellChannel?): State = when {
        channel != null -> if (check(channel)) State.ACTIVE else State.DEAD
        stampAlive(ctx) -> State.ACTIVE
        else -> State.UNKNOWN
    }

    fun text(s: State): String = when (s) {
        State.ACTIVE -> "已提权"
        State.DEAD -> "未提权"
        State.UNKNOWN -> "未检测"
    }

    // ---------- 提权成功后的登记 ----------

    /** 永久记录：上一次是用的哪条链（重启也不清） */
    fun markChain(ctx: Context, label: String) {
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
            .putString(KEY_CHAIN, label)
            .putLong(KEY_AT, System.currentTimeMillis())
            .apply()
        sessionChain = label
    }

    fun lastChain(ctx: Context): String? =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY_CHAIN, null)

    fun lastChainAt(ctx: Context): Long =
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).getLong(KEY_AT, 0L)

    /**
     * 让 root 写一个时间戳到本 App 私有目录。
     * 文件在 /data/data/<pkg>/files/，别的进程进不来；root 能写、能改成 644 给 App 读。
     */
    fun writeStamp(ctx: Context, channel: ShellChannel?, label: String) {
        val f = File(ctx.filesDir, STAMP)
        val up = SystemClock.elapsedRealtime()
        val safe = label.replace("'", "").replace("\"", "")
        val cmd = "su -c 'echo \"" + up + "|" + safe + "\" > " + f.absolutePath +
            "; chmod 644 " + f.absolutePath + "'"
        try {
            channel?.exec(cmd, 15)
        } catch (_: Throwable) {
        }
        // 通道不在时也要在本进程里留个底（能读到就算活着）
        try {
            if (!f.exists() || f.length() == 0L) {
                f.writeText("$up|$safe")
            }
        } catch (_: Throwable) {
        }
    }

    /** 戳还活着？uptime 变小 = 重启过 = 临时 root 没了 */
    fun stampAlive(ctx: Context): Boolean = try {
        val f = File(ctx.filesDir, STAMP)
        if (!f.exists()) return false
        val txt = f.readText().trim()
        val up = txt.substringBefore('|').toLongOrNull() ?: return false
        SystemClock.elapsedRealtime() >= up
    } catch (_: Throwable) {
        false
    }

    /** 戳里记的链（通道不在时也能显示上次是谁干的） */
    fun stampChain(ctx: Context): String? = try {
        val f = File(ctx.filesDir, STAMP)
        if (!f.exists()) null
        else f.readText().trim().substringAfter('|', "").ifBlank { null }
    } catch (_: Throwable) {
        null
    }

    fun clearStamp(ctx: Context) {
        try {
            File(ctx.filesDir, STAMP).delete()
        } catch (_: Throwable) {
        }
    }
}