package com.fj.lkyrt.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class RootService : Service() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        ensureChannel()
        startForeground(NOTI_ID, build("提权进行中", "正在运行漏洞链，请勿退出"))
        alive = true
        if (stopRequested) {
            // 服务还没起来就被要求停止：先满足 startForeground 契约再自己停，避免 RemoteServiceException
            stopRequested = false
            alive = false
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra("title") ?: "提权进行中"
        val text = intent?.getStringExtra("text") ?: "正在运行"
        notify(title, text)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "提权状态", NotificationManager.IMPORTANCE_LOW)
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun build(title: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun notify(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTI_ID, build(title, text))
    }

    companion object {
        private const val CHANNEL_ID = "lkyrt_run"
        private const val NOTI_ID = 39201

        @Volatile
        private var instance: RootService? = null

        @Volatile
        private var ctxRef: Context? = null

        @Volatile
        var alive = false
            private set

        @Volatile
        private var stopRequested = false

        fun start(ctx: Context, title: String = "提权进行中", text: String = "正在运行漏洞链，请勿退出") {
            ctxRef = ctx.applicationContext
            val i = Intent(ctx, RootService::class.java).apply {
                putExtra("title", title)
                putExtra("text", text)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun update(text: String) {
            val c = ctxRef ?: return
            val i = Intent(c, RootService::class.java).apply {
                putExtra("title", "提权进行中")
                putExtra("text", text)
            }
            try {
                c.startService(i)
            } catch (_: Throwable) {
            }
        }

        fun stop(ctx: Context) {
            if (!alive) {
                // 服务尚未完成 onCreate/startForeground，此刻 stopService 会触发
                // ForegroundServiceDidNotStartInTimeException（整个进程被杀）。
                // 记下请求，等 onCreate 里 startForeground 完成后自己停。
                stopRequested = true
                return
            }
            alive = false
            try {
                ctx.stopService(Intent(ctx, RootService::class.java))
            } catch (_: Throwable) {
            }
            instance = null
            ctxRef = null
        }
    }
}