package com.nutrilens.app.ui.screens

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MemoryEntity
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.springClickable
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.MemoryCategory
import com.nutrilens.engine.MemoryConsolidator
import com.nutrilens.engine.MemoryRecord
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
    var keeping by remember { mutableStateOf<VersionChoice?>(null) }
    var postponed by rememberSaveable { mutableStateOf(listOf<String>()) }
    val now = System.currentTimeMillis()
    val groups = groupMemories(memories)
    val versionGroups = remember(memories) { memoryVersionGroups(memories) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(
            title = "我的记忆",
            subtitle = if (memories.isEmpty()) null else "${memories.size} 条",
            onBack = onBack,
            actions = {
                if (memories.isNotEmpty()) {
                    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
                    Surface(
                        modifier = Modifier
                            .clip(Radius.pillShape)
                            .springClickable(onClick = onTidy),
                        shape = Radius.pillShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = if (isNeo) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null
                    ) {
                        Row(
                            Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AuroraThinkingOrb(size = 14.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("整理", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.screenH, end = Spacing.screenH,
                top = Spacing.sm, bottom = Spacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            items(
                versionGroups.filter { versionGroupKey(it) !in postponed },
                key = { "v_" + versionGroupKey(it) }
            ) { group ->
                VersionChoiceCard(
                    group = group,
                    now = now,
                    onKeep = { keep -> keeping = VersionChoice(keep, group.filter { it.id != keep.id }) },
                    onPostpone = { postponed = postponed + versionGroupKey(group) }
                )
            }

            item {
                EditorialNoteCard {
                    Text(
                        "隐私与整理",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "记忆只保存在本机，可随时修改或删除。识别或咨询时会作为参考发送给你配置的 AI 服务商。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        if (tidySummary.isBlank()) "开启后每天闲时自动整理：合并重复、归档长期未再提及的内容。"
                        else "$tidySummary（合并重复、归档过期）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (memories.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.Psychology,
                        title = "还没有记忆",
                        subtitle = "聊天时告诉我你的健康状况、饮食目标或忌口，我会记住",
                        modifier = Modifier.padding(top = Spacing.xl)
                    )
                }
            }

            groups.forEach { (category, list) ->
                item(key = "h_$category") {
                    SectionHeader(title = MemoryCategory.label(category))
                }
                items(list, key = { it.id }) { m ->
                    MemoryRow(m, now, onEdit = { editing = m }, onDelete = { deleting = m })
                }
            }

            if (memories.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = Spacing.md),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { confirmClear = true }) {
                            Text("清空全部", color = MaterialTheme.extraColors.danger)
                        }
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
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { onUpdate(m.id, text); editing = null }) { Text("保存") }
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
                TextButton(onClick = { onDelete(m.id); deleting = null }) {
                    Text("删除", color = MaterialTheme.extraColors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } }
        )
    }

    keeping?.let { choice ->
        AlertDialog(
            onDismissRequest = { keeping = null },
            title = { Text("只保留这一条？") },
            text = { Text(versionChoiceText(choice)) },
            confirmButton = {
                TextButton(onClick = { choice.drop.forEach { onDelete(it.id) }; keeping = null }) {
                    Text("删除其余", color = MaterialTheme.extraColors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { keeping = null }) { Text("取消") } }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部记忆？") },
            text = { Text("删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = { onClearAll(); confirmClear = false }) {
                    Text("清空", color = MaterialTheme.extraColors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

/** 同一件事的几个版本：让用户留一条。不自动删，也可以先不处理。 */
@Composable
private fun VersionChoiceCard(
    group: List<MemoryEntity>,
    now: Long,
    onKeep: (MemoryEntity) -> Unit,
    onPostpone: () -> Unit
) {
    AppCard(contentPadding = Spacing.md, containerColor = MaterialTheme.extraColors.warningContainer, elevated = false) {
        Text(
            "「${MemoryCategory.label(group.first().category)}」里有 ${group.size} 条说法不一样",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.extraColors.onWarningContainer
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "这类记忆不会自动清理，留哪条由你定。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extraColors.onWarningContainer
        )
        group.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        m.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extraColors.onWarningContainer
                    )
                    Text(
                        relativeTime(now, m.lastSeenAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extraColors.onWarningContainer
                    )
                }
                TextButton(onClick = { onKeep(m) }) { Text("留这条") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onPostpone) { Text("先不处理") }
        }
    }
}

@Composable
private fun MemoryRow(m: MemoryEntity, now: Long, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppCard(contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    m.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    "${m.mentions} 次 · ${relativeTime(now, m.lastSeenAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(Spacing.xs))
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "修改", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** 用户在版本卡上选定的结果：留 [keep]，删 [drop]。 */
internal data class VersionChoice(val keep: MemoryEntity, val drop: List<MemoryEntity>)

/** 需要用户取舍的记忆：同一受保护分类里只有数字不同的几条，组内最近提及的在前。 */
internal fun memoryVersionGroups(memories: List<MemoryEntity>): List<List<MemoryEntity>> {
    val byId = memories.associateBy { it.id }
    return MemoryConsolidator.versionConflicts(
        memories.map { MemoryRecord(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions) }
    ).map { group -> group.mapNotNull { byId[it.id] } }
}

/** 一组版本的标识：成员变了（删了一条、又记了一条）就是新的一组，「先不处理」不再对它生效。 */
internal fun versionGroupKey(group: List<MemoryEntity>): String = group.map { it.id }.sorted().joinToString("-")

/** 确认框正文：写明留哪条、删哪几条。 */
internal fun versionChoiceText(choice: VersionChoice): String =
    "保留：${choice.keep.content}\n删除：${choice.drop.joinToString("；") { it.content }}"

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
