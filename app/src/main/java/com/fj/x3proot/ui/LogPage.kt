package com.fj.x3proot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fj.x3proot.core.LogBus
import com.fj.x3proot.core.LogLevel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
fun LogPage() {
    val lines by LogBus.lines.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    val shown = remember(lines, filter) {
        when (filter) {
            1 -> lines.filter { it.level == LogLevel.DEBUG }
            2 -> lines.filter { it.level == LogLevel.OK }
            3 -> lines.filter { it.level == LogLevel.ERR }
            else -> lines
        }
    }
    val errCount = remember(lines) { lines.count { it.level == LogLevel.ERR } }
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Text("日志", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(shown.size.toString() + " 行", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(if (errCount == 0) "全部正常" else "有 " + errCount + " 条错误", fontSize = 13.sp)
            }
            Row {
                TextButton("复制", onClick = {
                    clip.setText(AnnotatedString(shown.joinToString("\n") { it.time + "  " + it.level.tag + "  " + it.msg }))
                })
                TextButton("清空", onClick = { LogBus.clear() })
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            listOf("全部", "调试", "成功", "错误").forEachIndexed { i, name ->
                TextButton(name, onClick = { filter = i })
            }
        }

        Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(T.radius)).background(T.term)
        ) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    listOf(0xFFF26D6D, 0xFFF2C14E, 0xFF59C98A).forEach {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Color(it)))
                        Box(Modifier.size(6.dp))
                    }
                    Text("  x3p · log", fontSize = 13.sp, color = androidx.compose.ui.graphics.Color(0xFF8B98A6), modifier = Modifier.padding(start = 8.dp))
                    Box(Modifier.fillMaxWidth())
                    Text(shown.size.toString(), fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFF8B98A6))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(androidx.compose.ui.graphics.Color(0xFF232A31)).padding(top = 6.dp))
                if (shown.isEmpty()) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂无日志", fontSize = 15.sp, color = androidx.compose.ui.graphics.Color(0xFFE9EFF5))
                        Text("回到主页点「一键提权」开始", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFF8B98A6), modifier = Modifier.padding(top = 6.dp))
                    }
                } else {
                    val st = rememberLazyListState()
                    LaunchedEffect(shown.size) {
                        if (shown.isNotEmpty()) st.scrollToItem(shown.size - 1)
                    }
                    LazyColumn(
            state = st,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 6.dp, bottom = 16.dp)
        ) {
                        itemsIndexed(shown) { _, l ->
                            Text(
                                l.time + " " + l.level.tag + " " + l.msg,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = when (l.level) {
                                    LogLevel.OK -> androidx.compose.ui.graphics.Color(0xFF6FE39A)
                                    LogLevel.ERR -> androidx.compose.ui.graphics.Color(0xFFFF8B8B)
                                    LogLevel.DEBUG -> androidx.compose.ui.graphics.Color(0xFFEDF2F7)
                                },
                                modifier = Modifier.padding(vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.height(12.dp))
    }
}