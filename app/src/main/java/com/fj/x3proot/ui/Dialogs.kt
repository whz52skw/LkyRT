package com.fj.x3proot.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 纯白实心卡片 —— 弹窗里一律用它，不用 XCard。
 * XCard 是半透明的（跟"液态玻璃"开关联动），弹窗背后是桌面/别的内容，
 * 透出来会花，看着难受。弹窗必须实心白底。
 */
@Composable
private fun SolidCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White),
        content = content
    )
}

@Composable
private fun HDiv() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(T.line))
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center
        ) {
            SolidCard(Modifier.padding(horizontal = 24.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text(title, fontSize = 18.sp, color = Color(0xFF12161C))
                    Spacer(Modifier.height(10.dp))
                    Text(body, fontSize = 13.sp, color = Color(0xFF6B7280))
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth()) {
                        TextButton("取消", onDismiss, Modifier.weight(1f))
                        Spacer(Modifier.height(0.dp))
                        TextButton(confirmText, onConfirm, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

data class LicenseItem(val name: String, val license: String, val url: String, val useFor: String)

val LICENSE_ITEMS = listOf(
    LicenseItem("Kotlin 标准库", "Apache-2.0", "github.com/JetBrains/kotlin", "运行语言"),
    LicenseItem("JetBrains Compose", "Apache-2.0", "github.com/JetBrains/compose-multiplatform", "声明式 UI"),
    LicenseItem("AndroidX", "Apache-2.0", "github.com/androidx/androidx", "系统组件"),
    LicenseItem("Miuix", "Apache-2.0", "github.com/miuix-kotlin-multiplatform/miuix", "界面样式"),
    LicenseItem("Shizuku API", "Apache-2.0", "github.com/RikkaApps/Shizuku-API", "shell 通道"),
    LicenseItem("KernelSU", "GPL-2.0", "github.com/tiann/KernelSU", "内核模块框架"),
    LicenseItem("SukiSU Nova", "GPL-3.0", "github.com/SukiSU-Nova/SukiSU-Nova", "root 管理器"),
    LicenseItem("CVE-2026-98260 利用代码", "MIT", "github.com/AzirX1337", "提权引擎")
)

@Composable
fun LicenseDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)),
            contentAlignment = Alignment.Center
        ) {
            SolidCard(Modifier.padding(horizontal = 24.dp)) {
                Column(Modifier.padding(18.dp)) {
                    Text("开源许可", fontSize = 18.sp, color = Color(0xFF12161C))
                    Spacer(Modifier.height(6.dp))
                    Text("本应用打包了以下第三方组件，各遵循其上游许可证", fontSize = 12.sp, color = Color(0xFF6B7280))
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                        LICENSE_ITEMS.forEach { item ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(item.name, fontSize = 14.sp, color = Color(0xFF12161C))
                                    Spacer(Modifier.height(0.dp))
                                    Box(Modifier.weight(1f))
                                    Text(item.license, fontSize = 11.sp, color = T.primary)
                                }
                                Text(item.url, fontSize = 11.sp, color = Color(0xFF8A9099))
                                Text("用途：${item.useFor}", fontSize = 11.sp, color = Color(0xFF8A9099))
                            }
                            HDiv()
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TextButton("关闭", onDismiss, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** 作者主页：两张卡片，点击分别跳 GitHub / 酷安 */
@Composable
fun AuthorDialog(author: String, github: String, coolapk: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    Dialog(properties = DialogProperties(usePlatformDefaultWidth = false), onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
            SolidCard(Modifier.padding(horizontal = 24.dp)) {
                Column(Modifier.padding(22.dp)) {
                    Text("作者 " + author, fontSize = 20.sp, color = Color(0xFF12161C))
                    Spacer(Modifier.height(6.dp))
                    Text("点下面任意一处打开对应主页", fontSize = 13.sp, color = Color(0xFF6B7280))
                    Spacer(Modifier.height(16.dp))
                    AuthorLink("GitHub", "github.com/whz52skw", Color(0xFF12161C)) {
                        openUrl(ctx, github)
                    }
                    Spacer(Modifier.height(10.dp))
                    AuthorLink("酷安", "coolapk.com/u/44469134", Color(0xFF0EA5A4)) {
                        openCoolapk(ctx, coolapk)
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .clip(RoundedCornerShape(14.dp)).background(Color(0xFFF1F3F5))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) { Text("关闭", fontSize = 16.sp, color = Color(0xFF12161C)) }
                }
            }
        }
    }
}

@Composable
private fun AuthorLink(title: String, sub: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF7F8FA))
            .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = color)
            Text(sub, fontSize = 12.sp, color = Color(0xFF8A9099))
        }
        Text(">", fontSize = 15.sp, color = Color(0xFF8A9099))
    }
}

/** 打开网页：走浏览器 */
private fun openUrl(ctx: Context, url: String) {
    try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i, ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle())
    } catch (_: Throwable) {
    }
}

/** 打开酷安：装了就用酷安 App 直接进主页，没装就退回浏览器 */
private fun openCoolapk(ctx: Context, url: String) {
    try {
        val pm = ctx.packageManager
        val inApp = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        inApp.setPackage("com.coolapk.market")
        inApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pm.resolveActivity(inApp, 0) != null) {
            ctx.startActivity(inApp, ActivityOptions.makeCustomAnimation(ctx, 0, 0).toBundle())
            return
        }
    } catch (_: Throwable) {
    }
    openUrl(ctx, url)
}
