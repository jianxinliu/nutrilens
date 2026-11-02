package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ScanSessions
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.severityColor
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<HistoryEntity>,
    onOpen: (HistoryEntity) -> Unit,
    onDelete: (HistoryEntity) -> Unit,
    onClear: () -> Unit,
    onAskSession: ((List<HistoryEntity>) -> Unit)? = null
) {
    var showConfirm by remember { mutableStateOf(false) }
    val sessions = remember(items) { ScanSessions.group(items) }
    // 默认展开最近两组，其余折叠
    var collapsed by remember { mutableStateOf(setOf<Long>()) }
    var initialized by remember { mutableStateOf(false) }
    if (!initialized && sessions.isNotEmpty()) {
        collapsed = sessions.drop(2).map { it.key }.toSet(); initialized = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("历史记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (items.isNotEmpty()) {
                TextButton(onClick = { showConfirm = true }) { Text("清空") }
            }
        }

        if (items.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("还没有扫描记录", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("扫描一个食品标签后，结果会保存到这里。", color = Muted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sessions.forEach { s ->
                    val open = s.key !in collapsed
                    item(key = "s${s.key}") {
                        SessionHeader(
                            s = s, open = open,
                            onToggle = { collapsed = if (open) collapsed + s.key else collapsed - s.key },
                            onAsk = if (onAskSession != null && s.items.size >= 2) ({ onAskSession(s.items) }) else null
                        )
                    }
                    if (open) {
                        items(s.items, key = { it.id }) { item ->
                            HistoryCard(item = item, onOpen = { onOpen(item) }, onDelete = { onDelete(item) })
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("清空历史记录") },
            text = { Text("确定要删除全部历史记录吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; onClear() }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SessionHeader(s: ScanSessions.Session, open: Boolean, onToggle: () -> Unit, onAsk: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                (if (open) "▾ " else "▸ ") + ScanSessions.title(s),
                fontWeight = FontWeight.Bold, fontSize = 14.sp
            )
            val parts = buildList {
                add("${s.items.size} 件")
                if (s.bad > 0) add("${s.bad} 件需少吃")
                if (s.warn > 0) add("${s.warn} 件适量")
                if (s.good > 0) add("${s.good} 件推荐")
            }
            Text(parts.joinToString(" · "), fontSize = 12.sp, color = Muted)
        }
        if (onAsk != null) {
            TextButton(onClick = onAsk) { Text("AI 点评这组", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryEntity, onOpen: () -> Unit, onDelete: () -> Unit) {
    val c = severityColor(item.verdictLevel)
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.imagePath != null) {
                Box {
                    ScanThumbnail(item.imagePath, 52.dp)
                    Box(
                        modifier = Modifier.align(Alignment.TopStart).padding(3.dp)
                            .size(10.dp).clip(RoundedCornerShape(5.dp)).background(c)
                    )
                }
            } else {
                Box(
                    modifier = Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(c)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                Text(item.verdictTitle, color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(
                    if (item.isIngredients) item.subtitle
                    else "能量 ${item.energyKJ}kJ · 钠 ${item.sodiumMg}mg · 糖 ${fmt(item.sugarG)}g",
                    fontSize = 12.sp, color = Muted
                )
                Text(formatTime(item.createdAt), fontSize = 11.sp, color = Muted)

            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Muted)
            }
        }
    }
}

private fun formatTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

private fun fmt(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)
