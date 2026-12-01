package com.fj.x3proot.core

/**
 * 判断当前是否已提权。
 *
 * 注意：/proc/modules 与 /system/bin/su 在 untrusted_app 域下会被 SELinux 挡掉
 * （实测 Permission denied），所以只能借 shell 通道问一次 su。
 */
object RootState {

    fun check(channel: ShellChannel?): Boolean {
        if (channel == null) return false
        return try {
            val r = channel.exec("su -c id", 10)
            r.out.contains("uid=0")
        } catch (_: Throwable) {
            false
        }
    }

    fun text(active: Boolean): String = if (active) "已提权 · su 可用" else "未提权"
}
