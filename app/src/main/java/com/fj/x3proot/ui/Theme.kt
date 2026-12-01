package com.fj.x3proot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fj.x3proot.core.LogBus

object T {
    val primary = Color(0xFF0EA5A4)
    val primarySoft = Color(0xFFE6F7F7)
    val danger = Color(0xFFE5484D)
    val ok = Color(0xFF18A957)
    val text = Color(0xFF12161C)
    val sub = Color(0xFF8A9099)
    val line = Color(0xFFEDEFF2)
    val bg = Color(0xFFF6F7F9)
    val card = Color(0xFFFFFFFF)
    val term = Color(0xFF12161B)
    val termText = Color(0xFFD6DEE6)
    val radius = 18.dp
}

@Composable
fun XCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(T.radius)
    val alpha = if (LogBus.glass) 0.58f else 1f
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = alpha))
            .border(1.dp, Color.White.copy(alpha = 0.9f), shape),
        content = content
    )
}