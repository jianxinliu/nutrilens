package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.SpecialGroup
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.GradientCta
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 首页：标签扫描仍是主工具入口；记一餐与今日饮食并列可达。
 */
@Composable
fun HomeScreen(
    history: List<HistoryEntity>,
    onScan: () -> Unit,
    onConsult: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdditives: () -> Unit,
    onOpenStandards: () -> Unit = {},
    onOpenRecord: (HistoryEntity) -> Unit,
    mealsToday: List<MealEntity> = emptyList(),
    dietGroups: Set<SpecialGroup> = emptySet(),
    onOpenMeal: () -> Unit = {},
    onAddMeal: () -> Unit = {},
    onAddMealText: (String) -> Unit = {},
    onAddWater: () -> Unit = {},
    onChangeCupMl: (Int) -> Unit = {},
    waterCupMl: Int = 250,
    mealRecognizing: Boolean = false
) {
    val recent = history.take(3)
    // 「记录一餐」先问方式：拍照 / 文字 / 喝一杯，三条入口共用同一个动作
    var showRecordMenu by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showCupDialog by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
            .padding(bottom = Spacing.xxxl)
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Text(
            "食鉴 · 营养与健康",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "拍一下，读懂你吃的",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            GradientCta(
                title = "拍照识别",
                subtitle = "营养成分表 · 配料表",
                icon = Icons.Filled.CameraAlt,
                onClick = onScan,
                compact = true,
                modifier = Modifier.weight(1f)
            )
            GradientCta(
                title = "记录一餐",
                subtitle = "拍照或描述今天吃的",
                icon = Icons.Filled.Restaurant,
                onClick = { showRecordMenu = true },
                compact = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(Spacing.md))
        HomeStatusCard(meals = mealsToday, dietGroups = dietGroups, onClick = onOpenMeal)

        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            QuickAction(
                title = "健康咨询",
                subtitle = "随时问营养问题",
                icon = Icons.Filled.Forum,
                onClick = onConsult,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                title = "添加剂百科",
                subtitle = "查添加剂作用",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = onOpenAdditives,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(Spacing.md))
        QuickAction(
            title = "食品标准百科",
            subtitle = "看懂包装上的 GB 标准号，同类怎么挑",
            icon = Icons.Filled.Verified,
            onClick = onOpenStandards,
            modifier = Modifier.fillMaxWidth()
        )


        Spacer(Modifier.height(Spacing.lg))
        SectionHeader(
            title = "最近记录",
            trailing = if (history.isNotEmpty()) {
                { TextButton(onClick = onOpenHistory) { Text("全部") } }
            } else null
        )
        if (recent.isEmpty()) {
            AppCard {
                EmptyState(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "还没有记录",
                    subtitle = "拍一张营养成分表或配料表，开始积累你的饮食档案"
                )
            }
        } else {
            AppCard(contentPadding = 0.dp) {
                recent.forEachIndexed { i, item ->
                    RecentRow(item = item, onClick = { onOpenRecord(item) })
                    if (i != recent.lastIndex) AppDivider()
                }
            }
        }
    }

    if (showRecordMenu) {
        AlertDialog(
            onDismissRequest = { showRecordMenu = false },
            title = { Text("记录一餐") },
            text = {
                Column {
                    RecordMenuRow(
                        icon = Icons.Filled.CameraAlt,
                        title = "拍照记录",
                        subtitle = "拍下这一餐，帮你看吃了什么",
                        onClick = {
                            showRecordMenu = false
                            onAddMeal()
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.Edit,
                        title = "文字记录",
                        subtitle = "直接描述吃了什么",
                        onClick = {
                            showRecordMenu = false
                            showTextDialog = true
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.LocalDrink,
                        title = "喝一杯",
                        subtitle = "按常用杯量 $waterCupMl ml 记一杯水",
                        onClick = {
                            showRecordMenu = false
                            onAddWater()
                        },
                        trailing = {
                            TextButton(onClick = {
                                showRecordMenu = false
                                showCupDialog = true
                            }) { Text("改杯量") }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecordMenu = false }) { Text("取消") }
            }
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { if (!mealRecognizing) showTextDialog = false },
            title = { Text("文字记录这一餐") },
            text = {
                Column {
                    Text(
                        "不拍照，直接描述吃了什么，例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("例如：一碗米饭、番茄炒蛋、一杯牛奶") },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !mealRecognizing
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = manualText.trim()
                        if (text.isNotEmpty()) onAddMealText(text)
                    },
                    enabled = manualText.isNotBlank() && !mealRecognizing
                ) { Text(if (mealRecognizing) "识别中…" else "开始识别") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }, enabled = !mealRecognizing) { Text("取消") }
            }
        )
    }

    if (showCupDialog) {
        AlertDialog(
            onDismissRequest = { showCupDialog = false },
            title = { Text("一杯水多少毫升") },
            text = {
                Column {
                    Text(
                        "按自己常用的杯子选一个，之后「喝一杯」就按这个量记。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    listOf(150, 250, 350, 500).forEach { ml ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onChangeCupMl(ml)
                                    showCupDialog = false
                                }
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$ml ml",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            if (ml == waterCupMl) {
                                Text(
                                    "当前",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCupDialog = false }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun RecordMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Radius.smShape)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun HomeStatusCard(meals: List<MealEntity>, dietGroups: Set<SpecialGroup> = emptySet(), onClick: () -> Unit) {
    // 今天还没过完：规律维度只按已过用餐时间的正餐判断，时段变化时重新计算。
    val now = System.currentTimeMillis()
    val phase = com.nutrilens.engine.MealClock.phaseOf(now).key
    val stats = remember(meals, dietGroups, phase) {
        MealDayStats.compute(meals, groups = dietGroups, now = now)
    }
    AppCard(onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日饮食", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            StatusBadge(
                text = if (stats.mealCount <= 0) "待记录" else "${stats.mealCount} 餐",
                tone = if (stats.mealCount <= 0) StatusTone.NEUTRAL else StatusTone.INFO
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = if (stats.mealCount <= 0) "还没开始记一餐"
            else stats.foods.map { it.name }.distinct().take(6).joinToString("、"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = if (stats.mealCount <= 0) "记录一餐后，这里帮你整理吃了什么。" else mealHint(stats),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (stats.categories.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stats.categories.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (stats.mealCount > 0) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "食物种类 ${stats.report.foodKinds} / ${stats.report.foodKindTarget} 种",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (stats.report.special.isNotEmpty()) {
                Text(
                    text = "特别关注：" + stats.report.special.joinToString("、") { it.title },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun mealHint(stats: MealDayStats.Stats): String {
    if (stats.mealCount <= 0) return ""
    val warn = stats.report.dimensions.filter { it.status == DietStatus.WARN }.map { it.title }
    return when {
        warn.isEmpty() -> "膳食结构比较齐全，继续保持"
        warn.size <= 3 -> "需注意：${warn.joinToString("、")}"
        else -> "需注意：${warn.take(3).joinToString("、")} 等 ${warn.size} 项"
    }
}

@Composable
private fun QuickAction(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppCard(modifier = modifier, onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(Radius.smShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(Spacing.sm + 2.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentRow(item: HistoryEntity, onClick: () -> Unit) {
    val tone = severityTone(item.verdictLevel)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { if (item.isIngredients) "配料表" else "食品" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                formatTime(item.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        if (item.verdictTitle.isNotBlank()) {
            StatusBadge(text = item.verdictTitle, tone = tone)
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(start = Spacing.xs)
        )
    }
}

private fun formatTime(ts: Long): String {
    val now = System.currentTimeMillis()
    val sameDay = (now - ts) < 24L * 3600 * 1000
    val fmt = if (sameDay) "HH:mm" else "M月d日 HH:mm"
    return SimpleDateFormat(fmt, Locale.CHINA).format(Date(ts))
}
