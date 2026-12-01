package com.fj.x3proot.ui

import com.fj.x3proot.core.RootState
import com.fj.x3proot.core.Apps
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import com.fj.x3proot.core.ApkGate
import com.fj.x3proot.core.AppState
import com.fj.x3proot.core.Bundled
import com.fj.x3proot.core.Channels
import com.fj.x3proot.core.Cleaner
import com.fj.x3proot.core.Device
import com.fj.x3proot.core.HistoryStore
import com.fj.x3proot.core.LogBus
import com.fj.x3proot.core.NovaInstaller
import com.fj.x3proot.core.NovaState
import com.fj.x3proot.core.Progress
import com.fj.x3proot.core.Runner
import com.fj.x3proot.core.ShizukuShell
import com.fj.x3proot.core.Stage
import com.fj.x3proot.core.StellarShell

private fun toast(ctx: android.content.Context, s: String, long: Boolean = false) {
    // 可能从后台线程调用，Toast 必须在有 Looper 的线程上
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        android.widget.Toast.makeText(
            ctx, s,
            if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
fun HomePage(goLog: () -> Unit = {}) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var kernel by remember { mutableStateOf("读取中") }
    var novaLabel by remember { mutableStateOf("检测中") }
    var novaState by remember { mutableStateOf(NovaState.MISSING) }
    var shStatus by remember { mutableStateOf("检测中") }
    var stStatus by remember { mutableStateOf("检测中") }
    var channel by remember { mutableStateOf("检测中") }
    var hint by remember { mutableStateOf("") }
    var rootText by remember { mutableStateOf("检测中") }
    var pref by remember { mutableStateOf("") }
    var shReady by remember { mutableStateOf(false) }
    var stReady by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(Stage.IDLE) }
    var detail by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var showClean by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            tick++
        }
    }

    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            kernel = Device.kernelVersion()
            novaState = NovaInstaller.state(ctx)
            novaLabel = NovaInstaller.label(ctx)
            shStatus = ShizukuShell.status()
            stStatus = StellarShell.status(ctx)
            val chObj = Channels.best(ctx)
            channel = chObj?.label ?: "无可用通道"
            hint = Channels.hint(ctx)
            // 已提权就一直显示已提权（重启后会被下次检测纠正）；未提权时每 5 次刷新查一次，避免频繁起 su 进程
            if (rootText != "已提权") {
                if (tick % 5 == 0) rootText = if (RootState.check(chObj)) "已提权" else "未提权"
            }
            pref = Channels.pref(ctx)
            shReady = ApkGate.state(ctx, Bundled.SHIZUKU) == AppState.OK
            stReady = ApkGate.state(ctx, Bundled.STELLAR) == AppState.OK
        }
    }

    val last = remember(tick) { HistoryStore.all(ctx).firstOrNull() }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("LkyRT", Modifier.padding(start = 20.dp, top = 8.dp, bottom = 12.dp), fontSize = 30.sp)

        // ===== 通道选择 + 一键提权 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("通道 · $channel", fontSize = 18.sp)
                Spacer(Modifier.height(6.dp))
                Text(hint, fontSize = 12.sp, color = T.sub)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth()) {
                    TextButton(if (running) "执行中…" else "一键提权", {
                        if (running) return@TextButton
                        running = true
                        stage = Stage.PREFLIGHT
                        detail = "准备中 …"
                        goLog()
                        Thread {
                            val ch = Channels.best(ctx)
                            if (ch == null) {
                                LogBus.err("没有可用通道，请先选 Shizuku 或 Stellar 并完成授权")
                                running = false
                                stage = Stage.FAILED
                                detail = "没有可用通道"
                                tick++
                                return@Thread
                            }
                            Runner.start(ctx, ch,
                                { p: Progress ->
                                    stage = p.stage
                                    detail = p.detail
                                },
                                { ok: Boolean, msg: String ->
                                    running = false
                                    stage = if (ok) Stage.DONE else Stage.FAILED
                                    detail = msg
                                    tick++
                                })
                        }.start()
                    }, Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    TextButton("重新检测", {
                        Thread {
                            LogBus.ok(
                                "重新检测 → 通道 " + (Channels.best(ctx)?.label ?: "无")
                                    + " ｜ Shizuku " + ShizukuShell.status()
                                    + " ｜ Stellar " + StellarShell.status(ctx)
                                    + " ｜ Nova " + NovaInstaller.label(ctx)
                            )
                            tick++
                        }.start()
                    }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))

                // ===== 用户自己选：Shizuku 还是 Stellar =====
                Row(Modifier.fillMaxWidth()) {
                    TextButton(if (shReady) "用 Shizuku" else "装 Shizuku", {
                        Thread {
                            Channels.setPref(ctx, "shizuku")
                            val st = ApkGate.state(ctx, Bundled.SHIZUKU)
                            if (st != AppState.OK) {
                                LogBus.ok("开始安装 Shizuku（内置 13.6.0）")
                                ApkGate.install(ctx, Bundled.SHIZUKU)
                                toast(ctx, "正在安装 Shizuku，装完回来自动继续", true)
                            } else if (!ShizukuShell.available()) {
                                ShizukuShell.open(ctx)
                                LogBus.err("Shizuku 已安装但没在运行，已打开它，请点「启动」")
                                toast(ctx, "Shizuku 没在运行，已帮你打开，请点启动", true)
                            } else if (ShizukuShell.granted()) {
                                LogBus.ok("Shizuku 已授权，通道已选为 Shizuku")
                                toast(ctx, "Shizuku 已授权")
                            } else {
                                LogBus.ok("正在请求 Shizuku 授权…")
                                ShizukuShell.request { ok ->
                                    LogBus.ok(if (ok) "Shizuku 授权成功" else "Shizuku 未授权")
                                    tick++
                                }
                            }
                            tick++
                        }.start()
                    }, Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    TextButton(if (stReady) "用 Stellar" else "装 Stellar", {
                        Thread {
                            Channels.setPref(ctx, "stellar")
                            val st = ApkGate.state(ctx, Bundled.STELLAR)
                            if (st != AppState.OK) {
                                LogBus.ok("开始安装 Stellar（内置 1.1）")
                                ApkGate.install(ctx, Bundled.STELLAR)
                                toast(ctx, "正在安装 Stellar，装完回来自动继续", true)
                            } else {
                                StellarShell.open(ctx)
                                LogBus.ok("已打开 Stellar · 在 Stellar 里连接后会以它作为通道")
                                toast(ctx, "已打开 Stellar，连接后回来点「重新检测」")
                            }
                            tick++
                        }.start()
                    }, Modifier.weight(1f))
                }
                if (pref.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "当前选择：" + (if (pref == "shizuku") "Shizuku" else "Stellar"),
                        fontSize = 12.sp, color = T.sub
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // ===== 状态 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row2("漏洞利用", "CVE-2026-98260")
                HDivider()
                Row2("内核版本", kernel)
                HDivider()
                Row2("Shizuku", shStatus)
                HDivider()
                Row2("Stellar", stStatus)
                HDivider()
                Row2("Nova", novaLabel)
                HDivider()
                Row2("root 状态", if (rootText == "已提权") "已提权 · su 可用" else "未提权")
            }
        }
        Spacer(Modifier.height(14.dp))

        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Row2("当前状态", stage.text)
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, fontSize = 12.sp, color = T.sub)
                }
                Spacer(Modifier.height(10.dp))
                Row2(
                    "上一次",
                    if (last == null) "还没有记录"
                    else (if (last.ok) "成功" else "失败") + " · " + last.reason
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    TextButton(
                        when (novaState) {
                            NovaState.MISSING -> "安装 Nova"
                            NovaState.OLD -> "更新 Nova"
                            NovaState.OK -> "拉起 Nova"
                        },
                        {
                            if (novaState == NovaState.OK) {
                                if (!Apps.launch(ctx, Device.NOVA_PKG)) {
                                    LogBus.err("Nova 没有可启动的界面")
                                }
                            } else {
                                NovaInstaller.install(ctx)
                            }
                        },
                        Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    TextButton("清理临时文件", { showClean = true }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    TextButton("查看日志", goLog, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("说明", fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text("· 只支持 vivo X300（内核 6.12.58-g7dd0640b94c9）", fontSize = 12.sp, color = T.sub)
                Text("· 漏洞链 CVE-2026-98260，管理器只用 SukiSU Nova", fontSize = 12.sp, color = T.sub)
                Text("· 通道自己选：Shizuku 或 Stellar，选哪个就装哪个", fontSize = 12.sp, color = T.sub)
                Text("· 临时 root：重启后失效，不写入任何分区", fontSize = 12.sp, color = T.sub)
                Text("· 开机 90 秒内不执行，失败请重启后再试", fontSize = 12.sp, color = T.sub)
            }
        }
        Spacer(Modifier.height(12.dp))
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
                        LogBus.ok("清理完成：" + r.trim().lineSequence().last())
                    }.start()
                }
            },
            onDismiss = { showClean = false }
        )
    }
}

@Composable
private fun HDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(T.line))
}

@Composable
private fun Row2(label: String, value: String) {
    if (value.length > 24) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(label, fontSize = 14.sp)
            Text(value, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(label, Modifier.width(96.dp), fontSize = 14.sp)
            Text(
                value,
                Modifier.weight(1f),
                fontSize = 14.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
    }
}