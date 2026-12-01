package com.fj.x3proot.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fj.x3proot.core.HistoryStore
import com.fj.x3proot.core.RunRecord
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmt(ts: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts))

@Composable
fun HistoryPage() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(tick) { HistoryStore.all(ctx) }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text("历史", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("共 " + list.size + " 条", fontSize = 13.sp)
            }
            if (list.isNotEmpty()) {
                TextButton("清空", onClick = { HistoryStore.clear(ctx); tick++ })
            }
        }

        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无记录", fontSize = 16.sp)
                Text("每次提权会自动记一条", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item { Spacer(Modifier.height(12.dp)) }
        items(list) { r: RunRecord ->
                    XCard(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.padding(top = 7.dp).size(9.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (r.ok) T.ok else T.danger)
                            )
                            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                Text(if (r.ok) "提权成功" else "提权失败", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(r.reason, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(fmt(r.ts), fontSize = 12.sp)
                                Text((r.elapsedMs / 1000).toString() + "s", fontSize = 12.sp)
                            }
                            Box(
                                Modifier.padding(start = 8.dp, top = 2.dp).size(28.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0x11000000))
                                    .clickable { HistoryStore.remove(ctx, r.ts); tick++ },
                                contentAlignment = Alignment.Center
                            ) { Text("✕", fontSize = 13.sp, color = T.sub) }
                        }
                    }
                }
                item { Box(Modifier.padding(bottom = 20.dp)) }
            }
        }
    }
}