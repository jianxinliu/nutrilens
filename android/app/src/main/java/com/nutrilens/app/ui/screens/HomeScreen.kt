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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.CtaStyle
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.GradientCta
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.MealClock
import com.nutrilens.engine.SpecialGroup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 首页：温暖食物杂志风。
 * 顶部按时段问候 + 双色调行动卡（青绿扫标签 / 陶土记一餐）+ 今日饮食露图摘要 + 实用工具 + 最近记录缩略图。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    history: List<HistoryEntity>,
    onScan: () -> Unit,
    onConsult: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdditives: () -> Unit,
    onOpenStandards: () -> Unit = {},
    onOpenGlycemic: () -> Unit = {},
    onOpenRecord: (HistoryEntity) -> Unit,
    onLogRecordAsMeal: (HistoryEntity) -> Unit = {},
    mealsToday: List<MealEntity> = emptyList(),
    waterTodayMl: Int = 0,
    dailyTarget: DailyNutritionTarget? = null,
    streakDays: Int = 0,
    dietGroups: Set<SpecialGroup> = emptySet(),
    onOpenMeal: () -> Unit = {},
    onAddMeal: () -> Unit = {},
    onAddMealText: (String) -> Unit = {},
    onAddWater: () -> Unit = {},
    onChangeCupMl: (Int) -> Unit = {},
    waterCupMl: Int = 250,
    mealRecognizing: Boolean = false,
    mealTextError: String? = null
) {
    val recent = history.take(3)
    var showRecordMenu by remember { mutableStateOf(false) }
    var showScanPicker by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showCupDialog by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    // 成功会离开首页，弹窗跟着页面一起消失。失败留在这里，文字和原因都还在。
    LaunchedEffect(mealRecognizing) {
        if (mealRecognizing) showTextDialog = true
    }

    val now = System.currentTimeMillis()
    val greeting = remember(now / 600_000L) { editorialGreeting(now) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
            .padding(bottom = Spacing.xxxl)
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Text(
            greeting.eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            greeting.headline,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            GradientCta(
                title = "拍照识别",
                subtitle = "读懂包装与配料",
                icon = Icons.Filled.CameraAlt,
                onClick = onScan,
                compact = true,
                style = CtaStyle.BOTANICAL,
                modifier = Modifier.weight(1f)
            )
            GradientCta(
                title = "记录一餐",
                subtitle = "拍餐 · 文字 · 饮水",
                icon = Icons.Filled.Restaurant,
                onClick = { showRecordMenu = true },
                compact = true,
                style = CtaStyle.WARM,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(Spacing.cardGap))
        HomeStatusCard(
            meals = mealsToday,
            waterTodayMl = waterTodayMl,
            dailyTarget = dailyTarget,
            dietGroups = dietGroups,
            onClick = onOpenMeal
        )

        Spacer(Modifier.height(Spacing.cardGap))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            QuickAction(
                title = "健康咨询",
                subtitle = "随时问营养顾问",
                icon = Icons.Filled.Forum,
                iconTint = MaterialTheme.colorScheme.primary,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                onClick = onConsult,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                title = "添加剂百科",
                subtitle = "查配料与作用",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                iconTint = MaterialTheme.extraColors.warmAccent,
                iconBg = MaterialTheme.extraColors.warmContainer,
                onClick = onOpenAdditives,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            QuickAction(
                title = "食品标准百科",
                subtitle = "对照 GB 标准号",
                icon = Icons.Filled.Verified,
                iconTint = MaterialTheme.extraColors.info,
                iconBg = MaterialTheme.extraColors.infoContainer,
                onClick = onOpenStandards,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                title = "食物升糖指数",
                subtitle = "常见食物 GI 值",
                icon = Icons.Filled.TrendingUp,
                iconTint = MaterialTheme.colorScheme.primary,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                onClick = onOpenGlycemic,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(Spacing.xl))
        SectionHeader(
            title = "最近记录",
            trailing = if (history.isNotEmpty()) {
                { TextButton(onClick = onOpenHistory) { Text("查看全部") } }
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
                    if (i != recent.lastIndex) AppDivider(Modifier.padding(horizontal = Spacing.lg))
                }
            }
        }
    }

    if (showRecordMenu) {
        AlertDialog(
            onDismissRequest = { showRecordMenu = false },
            title = { Text("记录一餐") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    RecordMenuRow(
                        icon = Icons.Filled.CameraAlt,
                        title = "拍照记录",
                        subtitle = "拍下餐盘，估算营养与膳食结构",
                        tint = MaterialTheme.extraColors.warmAccent,
                        bg = MaterialTheme.extraColors.warmContainer,
                        onClick = {
                            showRecordMenu = false
                            onAddMeal()
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.Edit,
                        title = "文字记录",
                        subtitle = "直接说吃了什么，自动识别",
                        tint = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = {
                            showRecordMenu = false
                            showTextDialog = true
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "从识别记录加入",
                        subtitle = "把刚看过的包装记进这一餐",
                        tint = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer,
                        onClick = {
                            showRecordMenu = false
                            showScanPicker = true
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.LocalDrink,
                        title = "喝一杯",
                        subtitle = "按常用杯量 $waterCupMl ml 记一杯水",
                        tint = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer,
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

    if (showScanPicker) {
        val scans = history.filter { !it.isSample }.take(8)
        ModalBottomSheet(
            onDismissRequest = { showScanPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screenH)
                    .padding(bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text("加入已识别的食品", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (scans.isEmpty()) {
                    Text("还没有识别记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    scans.forEach { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(Radius.smShape)
                                .clickable { showScanPicker = false; onLogRecordAsMeal(item) }
                                .padding(vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScanThumbnail(path = item.imagePath, size = 52.dp)
                            Spacer(Modifier.width(Spacing.md))
                            Text(
                                item.title.ifBlank { "未命名食品" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { if (!mealRecognizing) showTextDialog = false },
            title = { Text("文字记录这一餐") },
            text = {
                Column {
                    Text(
                        "例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("描述食物与大致份量") },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !mealRecognizing
                    )
                    if (!mealTextError.isNullOrBlank()) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            mealTextError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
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
                        "选常用杯量，后续「喝一杯」默认按此记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    listOf(100, 150, 200, 250, 300, 350, 500, 750).forEach { ml ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(Radius.smShape)
                                .clickable {
                                    onChangeCupMl(ml)
                                    showCupDialog = false
                                }
                                .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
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

internal data class EditorialGreeting(val eyebrow: String, val headline: String)

internal fun editorialGreeting(nowMillis: Long): EditorialGreeting {
    val phase = MealClock.phaseOf(nowMillis)
    val headline = when (phase.key) {
        "breakfast" -> "早安，好好吃顿早餐"
        "morning" -> "上午好，今天想吃点什么？"
        "lunch" -> "午间好，好好吃顿饭"
        "afternoon" -> "下午好，记得补水加餐"
        "dinner" -> "傍晚好，看看今日搭配"
        "evening" -> "晚上好，回看今天的饮食"
        else -> "夜深了，早点休息"
    }
    return EditorialGreeting("食鉴 · 饮食手账", headline)
}

@Composable
private fun RecordMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Radius.smShape)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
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
private fun HomeStatusCard(
    meals: List<MealEntity>,
    waterTodayMl: Int,
    dailyTarget: DailyNutritionTarget?,
    dietGroups: Set<SpecialGroup> = emptySet(),
    onClick: () -> Unit
) {
    val now = System.currentTimeMillis()
    val phase = MealClock.phaseOf(now).key
    val stats = remember(meals, waterTodayMl, dietGroups, phase) {
        MealDayStats.compute(meals, waterMl = waterTodayMl, groups = dietGroups, now = now)
    }
    val mealPhotos = remember(meals) {
        meals.mapNotNull { ImagePaths.primary(it.imagePath) }.take(3)
    }
    val totalKcal = remember(meals) {
        val values = meals.mapNotNull { it.kcalMid }.filter { it > 0.0 }
        if (values.isEmpty()) null else values.sum().toInt()
    }

    AppCard(onClick = onClick, contentPadding = Spacing.lg) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日饮食手账", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            StatusBadge(
                text = if (stats.mealCount <= 0) "待记录" else "${stats.mealCount} 餐 · ${stats.report.foodKinds} 种",
                tone = if (stats.mealCount <= 0) StatusTone.NEUTRAL else StatusTone.SUCCESS
            )
        }
        Spacer(Modifier.height(Spacing.md))

        if (stats.mealCount <= 0) {
            Text(
                "今天还没记下第一餐",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                if (waterTodayMl > 0) "已记录饮水 $waterTodayMl ml；拍一餐或说一句，开始今天的结构与能量追踪。"
                else "拍张餐盘或说一句吃了什么，帮你估算营养、整理种类与下一餐建议。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stats.foods.map { it.name }.distinct().take(5).joinToString("、"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        mealHint(stats),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (mealPhotos.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                        mealPhotos.forEach { path ->
                            ScanThumbnail(path = path, size = 48.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (totalKcal != null) {
                    val kcalLabel = if (dailyTarget != null) "约 $totalKcal / ${dailyTarget.kcal.toInt()} kcal"
                    else "约 $totalKcal kcal"
                    HomeMetricPill(
                        text = kcalLabel,
                        fg = MaterialTheme.extraColors.warmAccent,
                        bg = MaterialTheme.extraColors.warmContainer
                    )
                }
                HomeMetricPill(
                    text = "种类 ${stats.report.foodKinds}/${stats.report.foodKindTarget}",
                    fg = MaterialTheme.colorScheme.primary,
                    bg = MaterialTheme.colorScheme.primaryContainer
                )
                if (waterTodayMl > 0) {
                    HomeMetricPill(
                        text = "饮水 ${waterTodayMl}ml",
                        fg = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer
                    )
                }
            }
            if (stats.report.special.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "特别关注：" + stats.report.special.joinToString("、") { it.title },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeMetricPill(text: String, fg: Color, bg: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = fg,
        modifier = Modifier
            .clip(Radius.pillShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

private fun mealHint(stats: MealDayStats.Stats): String {
    if (stats.mealCount <= 0) return ""
    val firstTip = stats.report.tips.firstOrNull()
    if (!firstTip.isNullOrBlank()) return "下一餐小贴士：$firstTip"
    val warn = stats.report.dimensions.filter { it.status == DietStatus.WARN }.map { it.title }
    return when {
        warn.isEmpty() -> "今天膳食结构比较均衡，继续保持"
        warn.size <= 2 -> "可补齐：${warn.joinToString("、")}"
        else -> "可补齐：${warn.take(2).joinToString("、")} 等 ${warn.size} 项"
    }
}

@Composable
private fun QuickAction(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppCard(modifier = modifier, onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(Radius.smShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    val hasPhoto = !ImagePaths.primary(item.imagePath).isNullOrBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasPhoto) {
            ScanThumbnail(path = item.imagePath, size = 44.dp)
            Spacer(Modifier.width(Spacing.md))
        }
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
