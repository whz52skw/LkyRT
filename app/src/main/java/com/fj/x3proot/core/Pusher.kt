package com.fj.x3proot.core

import android.util.Base64

/**
 * 把二进制推到设备可写目录。
 * 优先走通道的 stdin 直传（一次进程搞定），不支持才退回 base64 分块。
 */
object Pusher {

    fun push(channel: ShellChannel, dest: String, data: ByteArray, chunkSize: Int = 24000): Boolean {
        channel.exec("rm -f '" + dest + "' '" + dest + ".b64part'", 20)

        if (channel.push(dest, data)) {
            LogBus.ok("[push] 引擎直传完成 " + data.size + "B")
            return true
        }

        LogBus.debug("[push] 直传不可用，改用 base64 分块")
        val b64 = Base64.encodeToString(data, Base64.NO_WRAP)
        val tmp = dest + ".b64part"
        val total = (b64.length + chunkSize - 1) / chunkSize
        var i = 0
        var n = 0
        while (i < b64.length) {
            val end = minOf(i + chunkSize, b64.length)
            val part = b64.substring(i, end)
            val r = channel.exec("printf %s '" + part + "' >> '" + tmp + "'", 40)
            if (!r.ok) {
                LogBus.err("[push] 第 " + (n + 1) + "/" + total + " 块写入失败：" + r.out.trim().take(80))
                return false
            }
            i = end
            n++
            LogBus.debug("[push] " + n + "/" + total)
        }

        val r2 = channel.exec(
            "base64 -d '" + tmp + "' > '" + dest + "' && chmod 755 '" + dest + "'" +
                " && wc -c < '" + dest + "' && rm -f '" + tmp + "'",
            60
        )
        val size = r2.out.trim().lineSequence().lastOrNull()?.trim()?.toLongOrNull()
        if (!r2.ok || size != data.size.toLong()) {
            LogBus.err("[push] 校验失败，期望 " + data.size + "B 实际 " + (size ?: -1) + "B：" + r2.out.trim().take(120))
            return false
        }
        LogBus.ok("[push] 引擎分块推送完成 " + data.size + "B")
        return true
    }
}
