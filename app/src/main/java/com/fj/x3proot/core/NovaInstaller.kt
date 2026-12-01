package com.fj.x3proot.core

import android.content.Context

enum class NovaState(val text: String) {
    MISSING("未安装"),
    OLD("版本过低"),
    OK("可用")
}

/**
 * 兼容层：主页等处历史代码用的是 NovaInstaller，
 * 实际逻辑统一收拢到 ApkGate + Bundled，避免两套判定。
 */
object NovaInstaller {

    const val REQUIRED_CODE = 35115L

    private val app get() = Bundled.NOVA

    fun installed(ctx: Context): Boolean = ApkGate.installed(ctx, app.pkg)

    fun versionName(ctx: Context): String = ApkGate.versionName(ctx, app.pkg)

    fun versionCode(ctx: Context): Long = ApkGate.code(ctx, app.pkg)

    fun state(ctx: Context): NovaState = when (ApkGate.state(ctx, app)) {
        AppState.MISSING -> NovaState.MISSING
        AppState.OLD -> NovaState.OLD
        AppState.OK -> NovaState.OK
    }

    fun label(ctx: Context): String = ApkGate.label(ctx, app)

    fun install(ctx: Context) = ApkGate.install(ctx, app)
}