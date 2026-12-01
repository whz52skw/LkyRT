package com.fj.x3proot.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fj.x3proot.core.ApkGate
import com.fj.x3proot.core.Bundled
import com.fj.x3proot.core.AppState
import com.fj.x3proot.core.LogBus
import com.fj.x3proot.R
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text

private val TAB_ICONS = intArrayOf(
    R.drawable.ic_tab_home,
    R.drawable.ic_tab_log,
    R.drawable.ic_tab_history,
    R.drawable.ic_tab_settings
)
private val TAB_LABELS = arrayOf("主页", "日志", "历史", "设置")

@Composable
private fun BottomBar(page: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFF2F4F7)).pointerInput(Unit) { detectTapGestures { } }.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TAB_LABELS.forEachIndexed { i, name ->
            val active = page == i
            val tint = if (active) T.primary else Color(0xFF9AA0A6)
            Column(
                Modifier.clickable { onSelect(i) }.padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painterResource(TAB_ICONS[i]), null,
                    Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(tint)
                )
                Text(name, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
fun AppRoot() {
    var page by remember { mutableIntStateOf(0) }

    Scaffold(bottomBar = { BottomBar(page) { page = it } }) { _ ->
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(0xFFDFF3F2), Color(0xFFEFF4F8), Color(0xFFF7F8FA))
                )
            )
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 82.dp)) {
                ManagerGate()
                when (page) {
                    0 -> HomePage(goLog = { page = 1 })
                    1 -> LogPage()
                    2 -> HistoryPage()
                    else -> SettingsPage()
                }
            }
        }
    }
}

@Composable
private fun ManagerGate() {
    val ctx = LocalContext.current
    // 启动只检查 root 管理器（Nova）；Shizuku/Stellar 交给用户在主页自己选
    var novaState by remember { mutableStateOf(ApkGate.state(ctx, Bundled.NOVA)) }
    var show by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current

    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                novaState = ApkGate.state(ctx, Bundled.NOVA)
                if (novaState == AppState.OK) show = false
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(Unit) {
        novaState = ApkGate.state(ctx, Bundled.NOVA)
        show = novaState != AppState.OK
        if (show) LogBus.err("组件检查 · 缺少 " + Bundled.NOVA.label)
    }

    if (show) {
        val missing = novaState == AppState.MISSING
        val body = buildString {
            append("「SukiSU Nova」是 root 管理器，")
            if (missing) append("现在还没有安装。")
            else append("当前版本 " + ApkGate.versionName(ctx, Bundled.NOVA.pkg) + "，低于本 App 使用的 3.0.0-r1。")
            append("\n\n点下面的按钮用内置安装包装好/覆盖，装完回到 App 会自动检测并进入主页。")
        }
        ConfirmDialog(
            title = if (missing) "需要先安装管理器" else "管理器版本过低",
            body = body,
            confirmText = if (missing) "立即安装" else "立即更新",
            onConfirm = {
                show = false
                ApkGate.install(ctx, Bundled.NOVA)
            },
            onDismiss = { show = false }
        )
    }
}