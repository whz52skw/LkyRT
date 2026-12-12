package com.fj.lkyrt.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import kotlin.concurrent.thread
import com.fj.lkyrt.core.ApkGate
import com.fj.lkyrt.core.AppState
import com.fj.lkyrt.core.Bundled
import com.fj.lkyrt.core.ChainKind
import com.fj.lkyrt.core.ChainPref
import com.fj.lkyrt.core.Channels
import com.fj.lkyrt.core.Cleaner
import com.fj.lkyrt.core.Device
import com.fj.lkyrt.core.HistoryStore
import com.fj.lkyrt.core.KernelCompat
import com.fj.lkyrt.core.LogBus
import com.fj.lkyrt.core.NovaInstaller
import com.fj.lkyrt.core.NovaState
import com.fj.lkyrt.core.Progress
import com.fj.lkyrt.core.RootState
import com.fj.lkyrt.core.Runner
import com.fj.lkyrt.core.ShizukuShell
import com.fj.lkyrt.core.Stage
import com.fj.lkyrt.core.StellarShell

private val ACCENT_DEEP = Color(0xFF13314A)

private fun toast(ctx: android.content.Context, s: String, long: Boolean = false) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        android.widget.Toast.makeText(
            ctx, s,
            if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

private fun progressOf(stage: Stage, running: Boolean): Float = when (stage) {
    Stage.IDLE -> if (running) 0.08f else 0f
    Stage.PREFLIGHT -> 0.18f
    Stage.PREPARE -> 0.34f
    Stage.RUN -> 0.62f
    Stage.VERIFY -> 0.86f
    Stage.DONE -> 1f
    Stage.FAILED -> 1f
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
    var chainPref by remember { mutableStateOf(ChainPref.AUTO) }
    var lastChain by remember { mutableStateOf<String?>(null) }
    var sessionChain by remember { mutableStateOf<String?>(null) }
    var stampChain by remember { mutableStateOf<String?>(null) }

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
            if (rootText != "已提权") {
                val st = RootState.probe(ctx, chObj)
                rootText = RootState.text(st)
            }
            lastChain = RootState.lastChain(ctx)
            sessionChain = RootState.sessionChain
            stampChain = RootState.stampChain(ctx)
            pref = Channels.pref(ctx)
            shReady = ApkGate.state(ctx, Bundled.SHIZUKU) == AppState.OK
            stReady = ApkGate.state(ctx, Bundled.STELLAR) == AppState.OK
            chainPref = ChainPref.get(ctx)
        }
    }

    val last = remember(tick) { HistoryStore.all(ctx).firstOrNull() }
    val pct = progressOf(stage, running)

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {

        // ===== 顶部横幅（渐变 + 圆形标记）=====
        Box(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0B7C7B), Color(0xFF0EA5A4), Color(0xFF56C7A8))
                    )
                )
                .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("L", fontSize = 22.sp) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("LkyRT", fontSize = 24.sp)
                    Text("vivo X300 · 临时 root 工具箱", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }

        // ===== 主卡：状态环 + 选链 + 大按钮 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp)) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusRing(pct, stage, running)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                running -> "正在执行 · " + stage.text
                                stage == Stage.DONE -> "已完成"
                                stage == Stage.FAILED -> "上次失败"
                                else -> "准备就绪"
                            },
                            fontSize = 18.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (detail.isNotBlank()) detail else hint,
                            fontSize = 12.sp, color = T.sub
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("漏洞链", fontSize = 13.sp)
                Spacer(Modifier.height(2.dp))
                Text("不知道选哪个就选「自动」，软件按内核自己挑", fontSize = 11.sp, color = T.sub)
                Spacer(Modifier.height(8.dp))
                ChainRow(
                    "自动（推荐）",
                    "按当前内核自动挑一条能用的，不行再换下一条",
                    chainPref == ChainPref.AUTO
                ) {
                    chainPref = ChainPref.AUTO
                    ChainPref.set(ctx, ChainPref.AUTO)
                }
                ChainRow(
                    ChainKind.W61.label, ChainKind.W61.note,
                    chainPref == ChainKind.W61.id
                ) {
                    chainPref = ChainKind.W61.id
                    ChainPref.set(ctx, ChainKind.W61.id)
                }
                ChainRow(
                    ChainKind.T98260.label, ChainKind.T98260.note,
                    chainPref == ChainKind.T98260.id
                ) {
                    chainPref = ChainKind.T98260.id
                    ChainPref.set(ctx, ChainKind.T98260.id)
                }
                Spacer(Modifier.height(18.dp))
                Text("哪条漏洞在哪个内核能用", fontSize = 13.sp)
                Spacer(Modifier.height(2.dp))
                Text("表里没有的内核一律不跑；当前内核已标「当前」", fontSize = 11.sp, color = T.sub)
                Spacer(Modifier.height(8.dp))
                val avail = remember(kernel) { KernelCompat.availability(KernelCompat.detect(kernel)) }
                avail.forEach { a ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                a.name, fontSize = 13.sp,
                                fontWeight = if (a.current) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (a.current) {
                                Spacer(Modifier.width(6.dp))
                                Text("当前", fontSize = 10.sp, color = T.ok)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "系统 " + a.system + " · 内核 " + a.ver + " · " + a.hash,
                            fontSize = 11.sp, color = T.sub
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "99491 " + (if (a.w61) "可用" else "不可用") +
                                "　·　98260 " + (if (a.t98260) "可用" else "不可用"),
                            fontSize = 11.sp,
                            color = if (a.w61 || a.t98260) T.ok else T.sub
                        )
                    }
                    HDivider()
                }

                Spacer(Modifier.height(18.dp))
                BigButton(if (running) "执行中，请稍等" else "开始提权", running || stage == Stage.DONE && false) {
                    if (running) return@BigButton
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
                        Runner.start(
                            ctx, ch, chainPref,
                            { p: Progress ->
                                stage = p.stage
                                detail = p.detail
                            },
                            { ok: Boolean, msg: String ->
                                running = false
                                stage = if (ok) Stage.DONE else Stage.FAILED
                                detail = msg
                                tick++
                            }
                        )
                    }.start()
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    TextButton("查看日志", goLog, Modifier.weight(1f))
                }
            }
        }

        // ===== 三个指标 =====
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Metric("内核", kernel.substringBefore("-"), Modifier.weight(1f))
            Metric("通道", channel, Modifier.weight(1f))
            Metric("root", rootText, Modifier.weight(1f))
        }

        // ===== 通道与管理器设置 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                LogBus.ok("Shizuku 已授权")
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
                                LogBus.ok("已打开 Stellar · 连接后回来点「重新检测」")
                                toast(ctx, "已打开 Stellar，连接后回来点重新检测")
                            }
                            tick++
                        }.start()
                    }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "当前通道选择：" + (if (pref == "shizuku") "Shizuku" else if (pref == "stellar") "Stellar" else "自动"),
                    fontSize = 12.sp, color = T.sub
                )
            }
        }

        // ===== 明细 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Row2("漏洞链", if (chainPref == ChainPref.AUTO) "自动（按内核挑）" else ChainKind.of(chainPref).label)
                HDivider()
                Row2("本次 root", sessionChain ?: "本次未进行提权")
                HDivider()
                Row2("上次 root", lastChain ?: stampChain ?: "还没有记录")
                HDivider()
                Row2(
                    "root 判定",
                    when {
                        channel != "无可用通道" ->
                            if (rootText == "已提权") "通道实检 · su 可用" else "通道实检 · su 失败"
                        rootText == "已提权" -> "时间戳 · 未重启，root 还在"
                        else -> "无通道，检测不了"
                    }
                )
                HDivider()
                Row2("管理器", novaLabel)
                HDivider()
                Row2("Shizuku", shStatus)
                HDivider()
                Row2("Stellar", stStatus)
                HDivider()
                Row2("SELinux", Device.selinux())
                HDivider()
                Row2(
                    "上一次",
                    if (last == null) "还没有记录"
                    else (if (last.ok) "成功" else "失败 · " + last.reason.take(26))
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // ===== 工具 =====
        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        when (novaState) {
                            NovaState.MISSING -> "安装 Nova"
                            NovaState.OLD -> "更新 Nova"
                            NovaState.OK -> "拉起 Nova"
                        },
                        {
                            if (novaState == NovaState.OK) {
                                if (!com.fj.lkyrt.core.Apps.launch(ctx, Device.NOVA_PKG)) {
                                    LogBus.err("Nova 没有可启动的界面")
                                }
                            } else NovaInstaller.install(ctx)
                        },
                        Modifier.weight(1f)
                    )
                    TextButton("清理临时文件", { showClean = true }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(
                        "软重启激活模块",
                        {
                            val c = Channels.best(ctx)
                            if (c == null) LogBus.err("没有可用通道，先连 Shizuku 或 Stellar")
                            else thread(name = "lkyrt-soft") { Runner.softReboot(c) }
                        },
                        Modifier.weight(1f)
                    )
                    TextButton(
                        "清除一次锁",
                        {
                            val c = Channels.best(ctx)
                            if (c == null) LogBus.err("没有可用通道，先连 Shizuku 或 Stellar")
                            else thread(name = "lkyrt-retry") { Runner.clearRetryLock(c) }
                        },
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "软重启只重启框架，root 不会丢 —— Zygisk / LSPosed 模块靠它生效",
                    fontSize = 12.sp, color = T.sub
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        XCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("说明", fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text("· 自动识别内核：内核是哪一个，就用哪一套载荷，不写死", fontSize = 12.sp, color = T.sub)
                Text("· 已适配：" + KernelCompat.BUILDS.joinToString("、") { it.ver + "(" + it.hash.take(12) + ")" }, fontSize = 12.sp, color = T.sub)
                Text("· 两条链：99491（主，8–20 秒；6.12.58 / 6.12.81 都可用）/ 98260（备，仅 6.12.58）", fontSize = 12.sp, color = T.sub)
                Text("· 内核不在表里就直接停，不会硬跑打崩系统", fontSize = 12.sp, color = T.sub)
                Text("· 管理器只用 SukiSU Nova，su 由 ksud install 落地", fontSize = 12.sp, color = T.sub)
                Text("· 临时 root：重启后失效，不写入任何分区", fontSize = 12.sp, color = T.sub)
                Text("· 开机 90 秒内不执行；崩了就是重启，不是砖", fontSize = 12.sp, color = T.sub)
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showClean) {
        ConfirmDialog(
            title = "清理临时文件",
            body = "将删除以下内容：\n\n" +
                "/data/local/tmp/shark_g7dd0640b94c9\n" +
                "/data/local/tmp/lkyrt_w61\n" +
                "/data/local/tmp/shark_run.log、w61_run.log\n" +
                "/data/local/tmp/.lkyrt_* （全部临时文件）\n" +
                "/sys/kernel/tracing/instances/rd\n\n" +
                "不会删除任何用户数据，不会写入任何分区。",
            confirmText = "确认清理",
            onConfirm = {
                showClean = false
                val ch = Channels.best(ctx)
                if (ch == null) LogBus.err("清理失败：没有可用的 shell 通道")
                else Thread {
                    val r = Cleaner.clean(ch)
                    LogBus.ok("清理完成：" + r.trim().lineSequence().last())
                }.start()
            },
            onDismiss = { showClean = false }
        )
    }
}

/** 环形进度 */
@Composable
private fun StatusRing(pct: Float, stage: Stage, running: Boolean) {
    val c = when {
        stage == Stage.FAILED -> T.danger
        stage == Stage.DONE -> T.ok
        running -> T.primary
        else -> T.sub
    }
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(84.dp)) {
            val stroke = 7.dp.toPx()
            val d = size.minDimension - stroke
            val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            drawArc(
                color = Color(0xFFE9EDF1),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(d, d),
                style = Stroke(width = stroke)
            )
            if (pct > 0f) {
                drawArc(
                    color = c,
                    startAngle = -90f,
                    sweepAngle = 360f * pct.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(d, d),
                    style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
            }
        }
        Text(
            when {
                stage == Stage.FAILED -> "✕"
                stage == Stage.DONE -> "✓"
                running -> (pct * 100).toInt().toString() + "%"
                else -> "待命"
            },
            fontSize = if (running) 18.sp else 16.sp,
            color = if (running || stage == Stage.DONE || stage == Stage.FAILED) c else T.sub
        )
    }
}

/** 选链的一行：标题 + 说明 + 选中标记 */
@Composable
private fun ChainRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) T.primary.copy(alpha = 0.10f) else Color(0xFFF7F9FB))
            .border(
                1.dp,
                if (selected) T.primary else T.line,
                RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    color = if (selected) T.primary else T.text
                )
                Spacer(Modifier.height(2.dp))
                Text(sub, fontSize = 11.sp, color = T.sub)
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (selected) T.primary else Color(0xFFE3E8ED)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Text("✓", fontSize = 11.sp, color = Color.White)
            }
        }
    }
}

/** 大按钮：渐变胶囊 */
@Composable
private fun BigButton(text: String, disabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (disabled) Brush.linearGradient(listOf(Color(0xFFB9C2CB), Color(0xFFCFD6DC)))
                else Brush.linearGradient(listOf(Color(0xFF0EA5A4), ACCENT_DEEP))
            )
            .clickable(enabled = !disabled) { onClick() }
            .padding(vertical = 17.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 16.sp, color = Color.White)
    }
}

/** 指标小块 */
@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .border(1.dp, T.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Column {
            Text(label, fontSize = 11.sp, color = T.sub)
            Spacer(Modifier.height(3.dp))
            Text(value, fontSize = 13.sp)
        }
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
            Text(value, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp), color = T.sub)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(label, Modifier.width(96.dp), fontSize = 14.sp)
            Text(value, Modifier.weight(1f), fontSize = 14.sp, textAlign = TextAlign.End)
        }
    }
}