package com.nutrilens.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal100
import com.nutrilens.app.ui.theme.Teal700
import com.nutrilens.engine.MemoryCategory
import java.util.Calendar

@Composable
fun MemoryScreen(
    memories: List<MemoryEntity>,
    tidySummary: String = "",
    onTidy: () -> Unit = {},
    onBack: () -> Unit,
    onUpdate: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var deleting by remember { mutableStateOf<MemoryEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val groups = groupMemories(memories)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
            Text("我的记忆", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Teal100.copy(alpha = 0.5f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("记忆只保存在这台手机上。App 不会上传记忆；你可以在任何时候修改或删除。", fontSize = 13.sp)
                        Text("识别或咨询时，相关记忆会作为参考随请求发送给你配置的 AI 服务商。", fontSize = 11.sp, color = Muted)
                        Text(
                            if (tidySummary.isBlank()) "开启后会每天在后台整理：合并重复、归档长期没再提的，健康与过敏记录永久保留。"
                            else "$tidySummary（合并重复、归档过期，健康与过敏永久保留）",
                            fontSize = 11.sp, color = Muted
                        )
                    }
                }
            }

            if (memories.isEmpty()) {
                item {
                    Text(
                        "还没有记忆。聊天时告诉我你的健康状况、饮食目标或忌口，我会记住。",
                        fontSize = 13.sp, color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                    )
                }
            }

            groups.forEach { (category, list) ->
                item(key = "h_$category") {
                    Text(
                        MemoryCategory.label(category), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Teal700,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(list, key = { it.id }) { m ->
                    MemoryRow(m, now, onEdit = { editing = m }, onDelete = { deleting = m })
                }
            }

            if (memories.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = onTidy) { Text("立即整理", color = Teal700) }
                        TextButton(onClick = { confirmClear = true }) { Text("清空全部记忆", color = Bad) }
                    }
                }
            }
        }
    }

    editing?.let { m ->
        var text by remember(m.id) { mutableStateOf(m.content) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("修改记忆") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = { onUpdate(m.id, text); editing = null }
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("取消") } }
        )
    }

    deleting?.let { m ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这条记忆？") },
            text = { Text(m.content) },
            confirmButton = {
                TextButton(onClick = { onDelete(m.id); deleting = null }) { Text("删除", color = Bad) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部记忆？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = { onClearAll(); confirmClear = false }) { Text("清空", color = Bad) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun MemoryRow(m: MemoryEntity, now: Long, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.content, fontSize = 14.sp)
                Spacer(Modifier.height(2.dp))
                Text("${m.mentions} 次 · ${relativeTime(now, m.lastSeenAt)}", fontSize = 11.sp, color = Muted)
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "修改", tint = Muted, modifier = Modifier.size(20.dp)) }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Muted, modifier = Modifier.size(20.dp)) }
        }
    }
}

/** 按 [MemoryCategory.all] 的顺序分组，组内最近提及的在前；未知分类排在最后。 */
internal fun groupMemories(memories: List<MemoryEntity>): List<Pair<String, List<MemoryEntity>>> {
    val byCat = memories.groupBy { it.category }
    val order = MemoryCategory.all + (byCat.keys - MemoryCategory.all.toSet()).sorted()
    return order.mapNotNull { cat ->
        byCat[cat]?.sortedByDescending { it.lastSeenAt }?.let { cat to it }
    }
}

/** 相对时间：刚刚 / N分钟前 / N小时前 / 昨天 / N天前（7 天内）/ yyyy年M月d日。 */
internal fun relativeTime(now: Long, ts: Long): String {
    val diff = now - ts
    if (diff < 60_000L) return "刚刚"
    if (diff < 3_600_000L) return "${diff / 60_000L}分钟前"
    val days = calendarDaysBetween(ts, now)
    if (days == 0) return "${diff / 3_600_000L}小时前"
    if (days == 1) return "昨天"
    if (days < 7) return "${days}天前"
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    return "${c.get(Calendar.YEAR)}年${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日"
}

private fun calendarDaysBetween(from: Long, to: Long): Int {
    fun dayStart(t: Long) = Calendar.getInstance().apply {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val a = dayStart(from); val b = dayStart(to)
    var n = 0
    while (a.before(b) && n < 8) { a.add(Calendar.DAY_OF_MONTH, 1); n++ }
    return n
}
