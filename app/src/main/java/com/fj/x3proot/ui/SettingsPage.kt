package com.fj.x3proot.ui

import com.fj.x3proot.core.SuShell
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Switch
import com.fj.x3proot.core.Channels
import com.fj.x3proot.core.Cleaner
import com.fj.x3proot.core.HistoryStore
import com.fj.x3proot.core.LogBus
import com.fj.x3proot.core.ShizukuShell
import com.fj.x3proot.core.StellarShell

@Composable
fun SettingsPage() {
    val ctx = LocalContext.current
    var showLicense by remember { mutableStateOf(false) }
    var showClean by remember { mutableStateOf(false) }
    var showClearHist by remember { mutableStateOf(false) }
    var showReboot by remember { mutableStateOf(false) }
    var showAuthor by remember { mutableStateOf(false) }
    var histCount by remember { mutableStateOf(0) }
    var verbose by remember { mutableStateOf(LogBus.verbose) }
    var glass by remember { mutableStateOf(LogBus.glass) }
    var shText by remember { mutableStateOf("检测中") }
    var stText by remember { mutableStateOf("检测中") }
    var chText by remember { mutableStateOf("检测中") }

    // 每 2 秒刷新一次：卸载/停止服务后立刻反映，不会留着“已授权”
    LaunchedEffect(Unit) {
        while (true) {
            withContext(Dispatchers.IO) {
                histCount = HistoryStore.all(ctx).size
                shText = ShizukuShell.status()
                stText = StellarShell.status(ctx)
                chText = Channels.statusText(ctx)
            }
            kotlinx.coroutines.delay(2000)
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("设置", Modifier.padding(start = 20.dp, top = 8.dp, bottom = 12.dp), fontSize = 30.sp)

        // 关于
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("LkyRT 1.0.0", fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Text("临时 root 工具 · CVE-2026-98260", fontSize = 13.sp, color = T.sub)
                Text("仅支持 vivo X300 (PD2509) · 内核 6.12.58-g7dd0640b94c9", fontSize = 13.sp, color = T.sub)
                Text("管理器仅支持 SukiSU Nova", fontSize = 13.sp, color = T.sub)
                Text("重启后失效，不写入任何分区", fontSize = 13.sp, color = T.sub)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().clickable { showAuthor = true }.padding(vertical = 8.dp)) {
                    Text("作者 Lky", fontSize = 14.sp, color = T.primary)
                    Box(Modifier.weight(1f))
                    Text(">", fontSize = 15.sp, color = T.primary)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // 通道
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                SRow("Shizuku", shText) { ShizukuShell.request { } }
                HDivider()
                SRow("Stellar", stText) {
                    StellarShell.open(ctx)
                }
                HDivider()
                SRow("当前通道", chText) { }
            }
        }
        Spacer(Modifier.height(14.dp))

        // 开关
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("日志详细程度", fontSize = 15.sp)
                        Text(if (verbose) "详细（含调试行）" else "简洁（只记关键步骤）", fontSize = 12.sp, color = T.sub)
                    }
                    Switch(verbose, { on ->
                        verbose = on
                        LogBus.verbose = on
                    })
                }
                HDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("液态玻璃效果", fontSize = 15.sp)
                        Text(if (glass) "已开启（毛玻璃）" else "已关闭（纯色底）", fontSize = 12.sp, color = T.sub)
                    }
                    Switch(glass, { on ->
                        glass = on
                        LogBus.glass = on
                    })
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // 维护
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                SRow("清理临时文件", "删除 /data/local/tmp 的部署残留", onMore = { showClean = true })
                HDivider()
                SRow("清空历史记录", "共 $histCount 条", onMore = {
                    showClearHist = true
                })
                HDivider()
                SRow("重启设备", "重启后临时 root 失效，需要重新提权", onMore = { showReboot = true })
                HDivider()
                SRow("开源许可", "第三方组件与许可证", onMore = { showLicense = true })
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showLicense) {
        LicenseDialog { showLicense = false }
    }

    if (showClean) {
        ConfirmDialog(
            title = "清理临时文件",
            body = "将删除以下内容：\n\n" +
                "/data/local/tmp/shark_g7dd0640b94c9\n" +
                "/data/local/tmp/shark_run.log\n" +
                "/data/local/tmp/.x3p_mgr_ksud\n" +
                "/data/local/tmp/.x3p_* （全部临时文件）\n" +
                "/data/local/tmp/ko.bin\n" +
                "/sys/kernel/tracing/instances/rd\n\n" +
                "不会删除任何用户数据，不会写入任何分区。",
            confirmText = "确认清理",
            onConfirm = {
                showClean = false
                val ch = Channels.best(ctx)
                if (ch == null) {
                    LogBus.err("清理失败：没有可用的 shell 通道")
                } else {
                    Thread {
                        val r = Cleaner.clean(ch)
                        LogBus.ok("清理完成：${r.trim().lineSequence().last()}")
                    }.start()
                }
            },
            onDismiss = { showClean = false }
        )
    }

    if (showClearHist) {
        ConfirmDialog(
            title = "清空历史记录",
            body = "将删除全部 $histCount 条提权记录，不可恢复。",
            confirmText = "清空",
            onConfirm = {
                HistoryStore.clear(ctx)
                histCount = 0
                showClearHist = false
                LogBus.ok("历史记录已清空")
            },
            onDismiss = { showClearHist = false }
        )
    }

    if (showAuthor) {
        AuthorDialog(
            author = "Lky",
            github = "https://github.com/whz52skw",
            coolapk = "https://www.coolapk.com/u/44469134",
            onDismiss = { showAuthor = false }
        )
    }

    if (showReboot) {
        ConfirmDialog(
            title = "重启设备",
            body = "重启会清掉这次提权：\n" +
                "· 内核模块 kernelsu 会卸载\n" +
                "· root 权限消失，su 不能再用\n" +
                "· Nova 里的模块和超级用户列表不会丢（都在 /data/adb）\n\n" +
                "重启后要做三件事：\n" +
                "1. 等开机满 90 秒（引擎规则：90 秒内拒绝执行）\n" +
                "2. 打开 LkyRT，点「一键提权」\n" +
                "3. 成功后会拉起 Nova，模块自动恢复；失败就再重启重试\n\n" +
                "不写入任何分区，可以放心重启。",
            confirmText = "立即重启",
            onConfirm = {
                showReboot = false
                Thread {
                    try {
                        // 优先用 root（提权后 reboot 才真的能过），其次才是 shell 通道
                        val ok = if (SuShell.probe()) {
                            SuShell.exec("reboot", 5)
                            true
                        } else {
                            val ch = Channels.best(ctx)
                            if (ch == null) false else {
                                val r = ch.exec("reboot", 5)
                                r.out.contains("denied").not() && r.code == 0
                            }
                        }
                        if (ok) {
                            LogBus.ok("正在重启设备…")
                        } else if (SuShell.probe()) {
                            LogBus.err("重启失败：命令被系统拒绝")
                        } else {
                            LogBus.err("重启需要 root 或已在运行的 shell 通道，请先点「一键提权」，或长按电源键手动重启")
                        }
                    } catch (t: Throwable) {
                        LogBus.err("重启失败：" + t.javaClass.simpleName)
                    }
                }.start()
            },
            onDismiss = { showReboot = false }
        )
    }
}

@Composable
private fun HDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(T.line))
}

@Composable
private fun SRow(title: String, sub: String, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onMore() }.padding(vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(sub, fontSize = 12.sp, color = T.sub)
        }
        Spacer(Modifier.width(8.dp))
        Text(">", fontSize = 15.sp, color = T.sub)
    }
}