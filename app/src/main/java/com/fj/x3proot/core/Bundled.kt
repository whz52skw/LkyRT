package com.fj.x3proot.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.MediaStore

/** 一个随 App 一起打包的第三方组件。 */
data class BundledApp(
    val pkg: String,
    val label: String,
    val asset: String,
    val fileName: String,
    val minCode: Long,
    /** 界面上的短说明，例如「root 管理器」 */
    val role: String
)

enum class AppState(val text: String) {
    MISSING("未安装"),
    OLD("版本过低"),
    OK("可用")
}

object Bundled {
    /** SukiSU Nova —— root 管理器，内置 v3.0.0-r1 (35115) */
    val NOVA = BundledApp(
        "com.sukisu.nova", "SukiSU Nova", "nova.apk",
        "SukiSU-Nova-35115.apk", 35115L, "root 管理器"
    )

    /** Shizuku —— shell 通道，内置 13.6.0.r1086 */
    val SHIZUKU = BundledApp(
        "moe.shizuku.privileged.api", "Shizuku", "shizuku.apk",
        "Shizuku-13.6.0.apk", 1086L, "shell 通道"
    )

    /** Stellar —— 备用 shell 服务，内置 1.1 (101000) */
    val STELLAR = BundledApp(
        "roro.stellar.manager", "Stellar", "stellar.apk",
        "Stellar-1.1.apk", 101000L, "备用 shell 服务"
    )

    val ALL = listOf(NOVA, SHIZUKU, STELLAR)
}

object ApkGate {

    fun installed(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (t: Throwable) {
        android.util.Log.d("x3proot", "getPackageInfo($pkg) 失败: " + t)
        false
    }

    fun code(ctx: Context, pkg: String): Long = try {
        val pi = ctx.packageManager.getPackageInfo(pkg, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
    } catch (_: Throwable) {
        -1L
    }

    fun versionName(ctx: Context, pkg: String): String = try {
        ctx.packageManager.getPackageInfo(pkg, 0).versionName ?: "?"
    } catch (_: Throwable) {
        "?"
    }

    fun state(ctx: Context, app: BundledApp): AppState = when {
        !installed(ctx, app.pkg) -> AppState.MISSING
        code(ctx, app.pkg) < app.minCode -> AppState.OLD
        else -> AppState.OK
    }

    fun label(ctx: Context, app: BundledApp): String = when (state(ctx, app)) {
        AppState.MISSING -> "未安装"
        AppState.OLD -> "版本过低 · " + versionName(ctx, app.pkg) + " → 需更新"
        AppState.OK -> "已安装 · " + versionName(ctx, app.pkg)
    }

    /** 需要安装或更新的组件（顺序：Nova → Shizuku → Stellar）。 */
    fun pending(ctx: Context): List<BundledApp> =
        Bundled.ALL.filter { state(ctx, it) != AppState.OK }

    /** 把内置 APK 写到 Download 目录再用系统安装器打开。 */
    fun install(ctx: Context, app: BundledApp) {
        try {
            val bytes = ctx.assets.open(app.asset).use { it.readBytes() }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, app.fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore 插入失败")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("写入失败")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, done, null, null)

            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(i)
            LogBus.ok("已调起系统安装器 · " + app.label)
        } catch (t: Throwable) {
            LogBus.err("安装 " + app.label + " 失败: " + t.javaClass.simpleName + " " + (t.message ?: ""))
        }
    }
}