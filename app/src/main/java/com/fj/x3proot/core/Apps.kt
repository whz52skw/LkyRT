package com.fj.lkyrt.core

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent

/**
 * 无动画启动其它 App：默认的系统转场会让屏幕黑一下，
 * 传 makeCustomAnimation(0,0) 把进入/退出动画都置零，跳转就是瞬切。
 */
object Apps {

    fun launch(ctx: Context, pkg: String): Boolean = try {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) false else {
            // 只从非 Activity 上下文才加 NEW_TASK；Activity 里加了会让对方进独立任务栈，按返回直接回桌面
            if (ctx !is android.app.Activity) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            } else {
                i.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            val opts = ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle()
            if (ctx is android.app.Activity) postBackNotification(ctx)
            ctx.startActivity(i, opts)
            true
        }
    } catch (_: Throwable) {
        false
    }

    /** 跳外部 App 后留一条「回到 LkyRT」通知：外部 App 的返回键不受我们控制时用得上 */
    private fun postBackNotification(ctx: android.content.Context) {
        try {
            val nm = ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel("lkyrt_nav") == null) {
                    nm.createNotificationChannel(
                        android.app.NotificationChannel(
                            "lkyrt_nav", "返回提示", android.app.NotificationManager.IMPORTANCE_DEFAULT
                        )
                    )
                }
            }
            val back = android.content.Intent(ctx, Class.forName("com.fj.lkyrt.MainActivity")).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = android.app.PendingIntent.getActivity(
                ctx, 0, back,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = androidx.core.app.NotificationCompat.Builder(ctx, "lkyrt_nav")
                .setContentTitle("回到 LkyRT")
                .setContentText("点这里继续（刚才打开的是外部 App）")
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(7701, n)
        } catch (_: Throwable) {
        }
    }
}
