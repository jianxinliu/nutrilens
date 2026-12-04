package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ScanSessions
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.DestructiveConfirmDialog
import com.nutrilens.app.ui.components.EditorialSearchBar
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<HistoryEntity>,
    onOpen: (HistoryEntity) -> Unit,
    onDelete: (HistoryEntity) -> Unit,
    onClear: () -> Unit,
    onScan: () -> Unit,
    onAskSession: ((List<HistoryEntity>) -> Unit)? = null
) {
    var showConfirm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<HistoryEntity?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val searching = query.isNotBlank()
    val days = remember(items) { ScanSessions.groupByDay(items) }
    val shownDays = remember(items, query) { ScanSessions.groupByDay(ScanSessions.filterByName(items, query)) }
    // 切到别的 tab 再回来仍保留展开状态，不再退回「只展开最新两组」
    var collapsed by rememberSaveable(
        stateSaver = listSaver<Set<Long>, Long>(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf(emptySet<Long>()) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    if (!initialized && days.isNotEmpty()) {
        collapsed = days.drop(2).map { it.key }.toSet(); initialized = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = "记录",
            subtitle = if (items.isEmpty()) null else "共 ${items.size} 条",
            actions = {
                if (items.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("清空记录") },
                                onClick = { menuOpen = false; showConfirm = true }
                            )
                        }
                    }
                }
            }
        )

        if (items.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                title = "还没有记录",
                subtitle = "扫描一个食品标签后，结果会保存到这里，方便随时回看。",
                modifier = Modifier.fillMaxSize().padding(top = Spacing.xxxl),
                action = {
                    PrimaryButton(
                        text = "去拍照识别",
                        onClick = onScan,
                        icon = Icons.Filled.PhotoCamera,
                        modifier = Modifier.width(200.dp)
                    )
                }
            )
        } else {
            EditorialSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "按名称搜索",
                modifier = Modifier.padding(horizontal = Spacing.screenH)
            )
            if (shownDays.isEmpty()) {
                Text(
                    "没有名称匹配的记录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.screenH, vertical = Spacing.lg)
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.screenH, end = Spacing.screenH,
                    top = Spacing.sm, bottom = Spacing.xxxl
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                shownDays.forEach { day ->
                    // 搜索时全部展开，命中项不能藏在收起的组里
                    val open = searching || day.key !in collapsed
                    item(key = "d${day.key}") {
                        DayHeader(
                            day = day, open = open,
                            onToggle = {
                                if (!searching) collapsed = if (open) collapsed + day.key else collapsed - day.key
                            },
                            // 搜索结果只是当天的一部分，不提供整组点评
                            onAsk = if (!searching && onAskSession != null && day.items.size >= 2) ({ onAskSession(day.items) }) else null
                        )
                    }
                    if (open) {
                        items(day.items, key = { it.id }) { item ->
                            HistoryCard(item = item, onOpen = { onOpen(item) }, onDelete = { pendingDelete = item })
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        DestructiveConfirmDialog(
            title = "删除这条记录？",
            text = "「" + ScanSessions.displayName(item) + "」的识别结果会一并删除，无法恢复。",
            confirmText = "删除",
            onConfirm = { onDelete(item) },
            onDismiss = { pendingDelete = null }
        )
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("清空记录") },
            text = { Text("确定要删除全部历史记录吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; onClear() }) {
                    Text("清空", color = MaterialTheme.extraColors.danger, fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun DayHeader(day: ScanSessions.Day, open: Boolean, onToggle: () -> Unit, onAsk: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (open) Icons.Filled.ExpandMore else Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    ScanSessions.dayTitle(day),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    ScanSessions.daySummary(day.items),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onAsk != null) {
                TextButton(onClick = onAsk) { Text("AI 点评", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryEntity, onOpen: () -> Unit, onDelete: () -> Unit) {
    val tone = severityTone(item.verdictLevel)
    val reveal = 76.dp
    val revealPx = with(LocalDensity.current) { reveal.toPx() }
    var offset by remember { mutableStateOf(0f) }
    val drag = rememberDraggableState { delta ->
        offset = (offset + delta).coerceIn(-revealPx, 0f)
    }
    Box(Modifier.fillMaxWidth().clip(Radius.lgShape)) {
        // 静止时不画红色底层，否则它会在卡片圆角的抗锯齿处露出一圈
        if (offset != 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(Radius.lgShape)
                    .background(MaterialTheme.extraColors.danger)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.extraColors.onDanger,
                    modifier = Modifier.padding(end = Spacing.lg)
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.toInt(), 0) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        offset = if (offset < -revealPx / 2f) -revealPx else 0f
                    }
                )
        ) {
    AppCard(onClick = onOpen, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                if (item.imagePath != null) {
                    ScanThumbnail(item.imagePath, 52.dp)
                } else {
                    Box(
                        Modifier.size(52.dp).clip(Radius.smShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    ScanSessions.displayName(item),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(Spacing.xxs))
                // 时间单独占一行：与状态徽标同排时宽度不够会被挤成竖排
                Text(
                    formatTime(item.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.verdictTitle.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xxs))
                    StatusBadge(text = ScanSessions.displayVerdictTitle(item.verdictTitle), tone = tone)
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    if (item.isIngredients) item.subtitle
                    else "能量 ${item.energyKJ}kJ · 钠 ${item.sodiumMg}mg · 糖 ${fmt(item.sugarG)}g",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "删除这条记录",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
        }
    }
}

private fun formatTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

private fun fmt(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)
