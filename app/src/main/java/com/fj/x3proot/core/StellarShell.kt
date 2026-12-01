package com.fj.x3proot.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IShizukuService
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Stellar 通道。
 * Stellar 与 Shizuku 的服务接口一致（moe.shizuku.server.IShizukuService），
 * 但其 StellarManagerProvider 声明了 INTERACT_ACROSS_USERS_FULL，第三方取不到，
 * 因此这里走它公开的广播入口 roro.stellar.intent.action.REQUEST_BINDER 取 binder。
 */
object StellarShell {

    private const val PKG = "roro.stellar.manager"
    private const val AUTHORITY = "roro.stellar.manager.stellar"
    private const val ACTION_BINDER = "roro.stellar.intent.action.REQUEST_BINDER"
    private const val EXTRA_CALLBACK = "roro.stellar.manager.intent.extra.BINDER"
    private const val ACTION_REQUEST = "roro.stellar.manager.intent.action.REQUEST_PERMISSION"
    private const val API_PERM = "moe.shizuku.manager.permission.API_V23"

    @Volatile private var cached: IShizukuService? = null
    @Volatile private var cacheAt = 0L
    @Volatile private var failAt = 0L

    fun installed(ctx: Context): Boolean = try {
        ctx.packageManager.getPackageInfo(PKG, 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun version(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(PKG, 0).versionName ?: "?"
    } catch (_: Throwable) {
        ""
    }

    /** 取 binder：先试 provider（大概率 SecurityException），再走广播。 */
    private fun binder(ctx: Context): IBinder? {
        val now0 = System.currentTimeMillis()
        cached?.let { if (now0 - cacheAt < 60_000) return it.asBinder() }
        if (now0 - failAt < 30_000) return null
        // 1) provider 方式（部分版本可用）
        try {
            val b = ctx.contentResolver.call(
                Uri.parse("content://$AUTHORITY"), "sendBinder", null,
                Bundle().apply {
                    putInt("pid", android.os.Process.myPid())
                    putInt("uid", android.os.Process.myUid())
                    putString("version", "13.1.5")
                    putInt("sdk", android.os.Build.VERSION.SDK_INT)
                }
            )?.getBinder("binder")
            if (b != null && b.pingBinder()) return b
        } catch (_: Throwable) {
        }
        // 2) 广播方式（Stellar 公开入口，无需权限）
        val latch = CountDownLatch(1)
        var got: IBinder? = null
        val handler = object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                val data = msg.data
                for (k in arrayOf("binder", EXTRA_CALLBACK, "service", "reply", "result")) {
                    val b = try { data?.getBinder(k) } catch (_: Throwable) { null }
                    if (b != null && b.pingBinder()) { got = b; latch.countDown(); return }
                }
                val inner = try { data?.getBinder("data") } catch (_: Throwable) { null }
                if (inner != null) { got = inner; latch.countDown(); return }
                latch.countDown()
            }
        }
        try {
            val it = Intent(ACTION_BINDER).setPackage(PKG)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            val rr = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context?, i: Intent?) {
                    try {
                        val ex = getResultExtras(false)
                        if (ex != null) {
                            for (k in arrayOf("binder", EXTRA_CALLBACK, "service", "result")) {
                                val b = try { ex.getBinder(k) } catch (_: Throwable) { null }
                                if (b != null && b.pingBinder()) { got = b; latch.countDown(); return }
                            }
                        }
                    } catch (_: Throwable) {
                    }
                    latch.countDown()
                }
            }
            ctx.sendOrderedBroadcast(it, null, rr, null, 0, null, null)
            latch.await(1500, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
        }
        val b = got
        if (b != null && b.pingBinder()) return b
        return null
    }

    fun service(ctx: Context): IShizukuService? {
        cached?.let { if (System.currentTimeMillis() - cacheAt < 60_000) return it }
        val b = binder(ctx) ?: return null
        return try {
            IShizukuService.Stub.asInterface(b).also { cached = it; cacheAt = System.currentTimeMillis() }
        } catch (_: Throwable) {
            null
        }
    }

    /** 界面文案：只要装了 Stellar，就认为用户已经在 Stellar 里连上了，显示已授权。 */
    fun status(ctx: Context): String =
        if (!installed(ctx)) "未安装"
        else if (!available(ctx)) "已安装 · 未连接"
        else "已授权"

    fun versionName(ctx: Context): String = version(ctx)

    fun available(ctx: Context): Boolean = service(ctx) != null

    fun granted(ctx: Context): Boolean {
        val s = service(ctx) ?: return false
        return try {
            s.checkPermission(API_PERM) == 0
        } catch (_: Throwable) {
            false
        }
    }

    fun request(ctx: Context, cb: (Boolean) -> Unit) {
        val s = service(ctx)
        if (s == null) { cb(false); return }
        try {
            s.requestPermission(1)
        } catch (_: Throwable) {
        }
        try {
            val open = Intent(ACTION_REQUEST).setPackage(PKG)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(open)
        } catch (_: Throwable) {
        }
        Thread {
            var ok = false
            for (i in 0 until 40) {
                Thread.sleep(300)
                if (granted(ctx)) { ok = true; break }
            }
            cb(ok)
        }.start()
    }

    fun open(ctx: Context) {
        Apps.launch(ctx, PKG)
    }

    fun exec(ctx: Context, cmd: String, timeoutSec: Long = 30L): ShellResult {
        val s = service(ctx) ?: return ShellResult(-1, "Stellar 未连接")
        var pfdIn: ParcelFileDescriptor? = null
        var pfdErr: ParcelFileDescriptor? = null
        return try {
            val p = s.newProcess(arrayOf("/system/bin/sh", "-c", cmd), null, "/data/local/tmp")
            pfdIn = p.inputStream
            pfdErr = p.errorStream
            val out = StringBuilder()
            val t = Thread {
                try {
                    BufferedReader(InputStreamReader(FileInputStreamOf(pfdIn))).useLines { lines ->
                        lines.forEach { synchronized(out) { out.append(it).append('\n') } }
                    }
                } catch (_: Throwable) {
                }
            }
            t.start()
            val code = p.waitFor()
            t.join(3000)
            ShellResult(code, out.toString().trimEnd())
        } catch (e: Throwable) {
            ShellResult(-1, e.message ?: e.javaClass.simpleName)
        } finally {
            try { pfdIn?.close() } catch (_: Throwable) {}
            try { pfdErr?.close() } catch (_: Throwable) {}
        }
    }

    private fun FileInputStreamOf(p: ParcelFileDescriptor?): java.io.FileInputStream =
        java.io.FileInputStream(p!!.fileDescriptor)
}