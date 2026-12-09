package com.nutrilens.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ScanSessions
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.DestructiveConfirmDialog
import com.nutrilens.app.ui.components.EditorialSearchBar
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.neoHardShadow
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.components.springClickable
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class HistoryFilter(val label: String) {
    ALL("全部"),
    GOOD("较均衡"),
    ATTENTION("需留意")
}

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
    var filterKey by rememberSaveable { mutableStateOf(HistoryFilter.ALL.name) }
    var menuOpen by remember { mutableStateOf(false) }

    val filter = remember(filterKey) {
        HistoryFilter.entries.firstOrNull { it.name == filterKey } ?: HistoryFilter.ALL
    }
    val searching = query.isNotBlank() || filter != HistoryFilter.ALL

    val goodCount = remember(items) { items.count { it.verdictLevel == "good" } }
    val attentionCount = remember(items) { items.count { it.verdictLevel == "warn" || it.verdictLevel == "bad" } }

    val days = remember(items) { ScanSessions.groupByDay(items) }
    val filteredItems = remember(items, query, filter) {
        val byName = ScanSessions.filterByName(items, query)
        when (filter) {
            HistoryFilter.ALL -> byName
            HistoryFilter.GOOD -> byName.filter { it.verdictLevel == "good" }
            HistoryFilter.ATTENTION -> byName.filter { it.verdictLevel == "warn" || it.verdictLevel == "bad" }
        }
    }
    val shownDays = remember(filteredItems) { ScanSessions.groupByDay(filteredItems) }

    // 切到别的 tab 再回来仍保留展开状态
    var collapsed by rememberSaveable(
        stateSaver = listSaver<Set<Long>, Long>(save = { it.toList() }, restore = { it.toSet() })
    ) { mutableStateOf(emptySet<Long>()) }
    var initialized by rememberSaveable { mutableStateOf(false) }
    if (!initialized && days.isNotEmpty()) {
        collapsed = days.drop(2).map { it.key }.toSet(); initialized = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 统一杂志页眉：与首页、我的、饮食页同一套眉标 + 粗衬线标题 + 快捷动作
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenH)
                .padding(top = Spacing.lg, bottom = Spacing.sm),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "食鉴 · 扫描档案",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (items.isEmpty()) "记录" else "记录 · ${items.size}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (items.isNotEmpty()) {
                HistoryQuickScanPill(onClick = onScan)
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

        if (items.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "还没有记录",
                subtitle = "扫描一个食品标签后，结果会保存到这里，方便随时回看。",
                modifier = Modifier.fillMaxSize().padding(top = Spacing.xxxl),
                action = {
                    PrimaryButton(
                        text = "去拍照识别",
                        onClick = onScan,
                        icon = Icons.Rounded.PhotoCamera,
                        modifier = Modifier.width(200.dp)
                    )
                }
            )
        } else {
            EditorialSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "按名称搜索已扫描食品…",
                modifier = Modifier.padding(horizontal = Spacing.screenH)
            )
            Spacer(Modifier.height(Spacing.sm))

            // 结论筛选胶囊（自动响应三套视觉风格）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screenH),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                HistoryFilterPill(
                    label = "全部 ${items.size}",
                    selected = filter == HistoryFilter.ALL,
                    onClick = { filterKey = HistoryFilter.ALL.name }
                )
                HistoryFilterPill(
                    label = "较均衡 $goodCount",
                    selected = filter == HistoryFilter.GOOD,
                    onClick = { filterKey = HistoryFilter.GOOD.name }
                )
                HistoryFilterPill(
                    label = "需留意 $attentionCount",
                    selected = filter == HistoryFilter.ATTENTION,
                    onClick = { filterKey = HistoryFilter.ATTENTION.name }
                )
            }

            if (shownDays.isEmpty()) {
                Text(
                    "没有符合条件的记录",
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
                    val open = searching || day.key !in collapsed
                    item(key = "d${day.key}") {
                        DayHeader(
                            day = day,
                            open = open,
                            onToggle = {
                                if (!searching) collapsed = if (open) collapsed + day.key else collapsed - day.key
                            },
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
private fun HistoryQuickScanPill(onClick: () -> Unit) {
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val isDark = MaterialTheme.extraColors.isDark
    Surface(
        modifier = Modifier
            .padding(end = if (isNeo) 2.dp else 0.dp, bottom = if (isNeo) 2.dp else 0.dp)
            .neoHardShadow(
                cornerRadius = 999.dp,
                offset = if (isNeo) 2.dp else 0.dp,
                color = if (isDark) Color.Black else MaterialTheme.colorScheme.outline
            )
            .clip(Radius.pillShape)
            .springClickable(onClick = onClick),
        shape = Radius.pillShape,
        color = MaterialTheme.colorScheme.primary,
        border = if (isNeo) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.CameraAlt, contentDescription = "拍一张", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("拍一张", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun HistoryFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        style.style == VisualStyle.AURORA -> MaterialTheme.colorScheme.surface.copy(alpha = if (MaterialTheme.extraColors.isDark) 0.72f else 0.80f)
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = Modifier
            .clip(Radius.pillShape)
            .springClickable(onClick = onClick),
        shape = Radius.pillShape,
        color = bg,
        border = BorderStroke(
            if (isNeo) 1.5.dp else 0.75.dp,
            when {
                isNeo -> MaterialTheme.colorScheme.outline
                selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun DayHeader(day: ScanSessions.Day, open: Boolean, onToggle: () -> Unit, onAsk: (() -> Unit)?) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (open) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(Spacing.xs))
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
                Surface(
                    modifier = Modifier
                        .clip(Radius.pillShape)
                        .springClickable(onClick = onAsk),
                    shape = Radius.pillShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    border = if (isNeo) BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline) else null
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuroraThinkingOrb(size = 14.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "AI 点评",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryEntity, onOpen: () -> Unit, onDelete: () -> Unit) {
    val tone = severityTone(item.verdictLevel)
    val style = MaterialTheme.appStyle
    val revealPx = with(LocalDensity.current) { 78.dp.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember(item.id) { Animatable(0f) }
    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-revealPx, 0f)) }
    }
    // 不在外层 Box 加 .clip()，否则会裁掉 AppCard 的弥散柔影与手账粗野硬偏移阴影
    Box(Modifier.fillMaxWidth()) {
        if (offset.value < -2f) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(end = 2.dp, bottom = if (style.style == VisualStyle.NEO) style.hardShadowOffset else 0.dp)
                    .clip(RoundedCornerShape(style.cardRadius))
                    .background(MaterialTheme.extraColors.danger)
                    .clickable {
                        scope.launch { offset.snapTo(0f) }
                        onDelete()
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.extraColors.onDanger,
                    modifier = Modifier.padding(end = Spacing.lg)
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        scope.launch {
                            offset.animateTo(
                                targetValue = if (offset.value < -revealPx * 0.45f) -revealPx else 0f,
                                animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                    }
                )
        ) {
            AppCard(onClick = onOpen, contentPadding = Spacing.md) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.imagePath != null) {
                        ScanThumbnail(item.imagePath, 54.dp)
                    } else {
                        Box(
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(style.smallRadius))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ScanSessions.displayName(item),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                formatTime(item.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.verdictTitle.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            StatusBadge(text = ScanSessions.displayVerdictTitle(item.verdictTitle), tone = tone)
                        }
                        val summary = ScanSessions.cardSummary(item)
                        if (summary.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

private fun formatTime(ts: Long): String {
    val now = System.currentTimeMillis()
    val sameDay = (now - ts) < 24L * 3600 * 1000
    val fmt = if (sameDay) "HH:mm" else "M月d日 HH:mm"
    return SimpleDateFormat(fmt, Locale.CHINA).format(Date(ts))
}
