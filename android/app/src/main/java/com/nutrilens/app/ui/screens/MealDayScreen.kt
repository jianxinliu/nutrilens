package com.nutrilens.app.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.DailyNutritionDashboard
import com.nutrilens.app.ui.components.DietDimensionLegend
import com.nutrilens.app.ui.components.DietGapRow
import com.nutrilens.app.ui.components.DietPlateChart
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.MealDetailDialog
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.ScrollProgressBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealCombos
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.app.vm.glycemicBurden
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealJournalMeta
import com.nutrilens.app.vm.resolvedNutrition
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietDimension
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.nutrilens.engine.DietSchoolDayReport
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.MealCompanion
import com.nutrilens.engine.NextMealSuggestion
import com.nutrilens.engine.PatternTone
import com.nutrilens.engine.PersonalPattern
import com.nutrilens.engine.SpecialGroup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 饮食手账与陪伴页：
 * 今日营养与膳食结构 → 下一餐建议 → 照片时间轴手账 → AI 今日陪伴小结 → 个人饮食规律与近 7 天周报 → 常吃组合 → 饮食模式。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealDayScreen(
    meals: List<MealEntity>,
    waterLogs: List<WaterEntity>,
    waterTodayMl: Int,
    combos: List<MealCombos.Combo>,
    avoidMemos: List<String>,
    dietGroups: Set<SpecialGroup> = emptySet(),
    dailyTarget: DailyNutritionTarget? = null,
    personalPatterns: List<PersonalPattern> = emptyList(),
    streakDays: Int = 0,
    dayReviewText: String?,
    dayReviewLoading: Boolean,
    dayReviewError: String?,
    aiConfigured: Boolean,
    weekReport: DietWeekReport? = null,
    weekReportHasNew: Boolean = false,
    onWeekReportSeen: () -> Unit = {},
    dietSchoolFit: DietSchoolDayReport? = null,
    onOpenDietSchool: (() -> Unit)? = null,
    onRefreshDayReview: () -> Unit,
    onAskDayDiet: (String) -> Unit,
    onApplyCombo: (MealCombos.Combo) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onUpdateMealJournal: ((MealEntity, MealJournalMeta) -> Unit)? = null,
    onOpenWeek: () -> Unit,
    scanHistory: List<HistoryEntity> = emptyList(),
    waterCupMl: Int = 250,
    mealRecognizing: Boolean = false,
    mealTextError: String? = null,
    onAddMeal: () -> Unit = {},
    onAddMealText: (String) -> Unit = {},
    onAddWater: () -> Unit = {},
    onChangeCupMl: (Int) -> Unit = {},
    onLogRecordAsMeal: (HistoryEntity) -> Unit = {}
) {
    val now = remember(meals, waterTodayMl) { System.currentTimeMillis() }
    val stats = remember(meals, waterTodayMl, dietGroups, now) {
        MealDayStats.compute(meals, waterTodayMl, dietGroups, now)
    }
    val loggedMealTypes = remember(meals) { meals.map { it.mealType }.toSet() }
    val nextMeal = remember(stats, dailyTarget, dietSchoolFit, now, loggedMealTypes) {
        if (meals.isEmpty()) null
        else MealCompanion.suggestNextMeal(
            report = stats.report,
            consumed = stats.nutrition,
            target = dailyTarget,
            nowMillis = now,
            schoolFit = dietSchoolFit,
            loggedMealTypes = loggedMealTypes
        )
    }
    var detailMeal by remember { mutableStateOf<MealEntity?>(null) }
    var deletingMeal by remember { mutableStateOf<MealEntity?>(null) }
    var showRecordMenu by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = Spacing.screenH, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.cardGap)
    ) {
        // 杂志页眉
        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "今日饮食手账",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (streakDays >= 2) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(MaterialTheme.extraColors.warmContainer)
                        .padding(horizontal = Spacing.sm, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.warmAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "连记 $streakDays 天",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extraColors.onWarmContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (meals.isEmpty() && waterLogs.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Restaurant,
                title = "今天还没有餐食记录",
                subtitle = "拍一张或说一句，帮你估算营养",
                action = {
                    PrimaryButton(
                        text = "记录第一餐",
                        icon = Icons.Filled.Add,
                        onClick = { showRecordMenu = true }
                    )
                }
            )
            if (weekReport != null && weekReport.hasContent) {
                WeekReportSummaryCard(
                    report = weekReport,
                    patterns = personalPatterns,
                    hasNew = weekReportHasNew,
                    onOpen = { onWeekReportSeen(); onOpenWeek() }
                )
            }
            Spacer(Modifier.height(Spacing.md))
            return@Column
        }

        // 1. 今日营养与膳食结构卡
        DietStructureCard(
            meals = meals,
            stats = stats,
            waterTodayMl = waterTodayMl,
            dailyTarget = dailyTarget,
            dietSchoolFit = dietSchoolFit,
            onOpenDietSchool = onOpenDietSchool
        )
        

        // 2. 下一餐直接怎么吃（行动建议卡）
        if (nextMeal != null) {
            NextMealCard(
                suggestion = nextMeal,
                onPlanWithAi = { onAskDayDiet("plan") }
            )
            
        }

        // 3. 照片时间轴手账（含餐间隔、估算热量与体感标签）
        SectionHeader(
            title = "今日食光轴",
            subtitle = buildString {
                if (meals.isNotEmpty()) append("${meals.size} 餐")
                if (waterTodayMl > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("饮水 $waterTodayMl ml")
                }
            },
            trailing = {
                TextButton(onClick = { showRecordMenu = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("再记一餐", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
        val timeline = remember(meals, waterLogs) {
            val sortedMeals = meals.sortedBy { it.eatenAt }
            val mealEntries = sortedMeals.mapIndexed { idx, m ->
                val prevAt = if (idx > 0) sortedMeals[idx - 1].eatenAt else null
                TimelineEntry.Meal(m, prevAt)
            }
            val waterEntries = waterLogs.map { TimelineEntry.Water(it) }
            (mealEntries + waterEntries).sortedBy { it.at }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            timeline.forEach { entry ->
                when (entry) {
                    is TimelineEntry.Meal -> MealJournalTimelineCard(
                        meal = entry.meal,
                        prevMealAt = entry.prevMealAt,
                        onOpen = { detailMeal = entry.meal },
                        onEdit = { onEditMeal(entry.meal) },
                        onDelete = { deletingMeal = entry.meal },
                        onUpdateJournal = onUpdateMealJournal?.let { cb -> { meta -> cb(entry.meal, meta) } }
                    )
                    is TimelineEntry.Water -> WaterTimelineRow(entry.water)
                }
            }
        }
        

        // 4. AI 今日陪伴小结
        DayReviewCard(
            text = dayReviewText,
            loading = dayReviewLoading,
            error = dayReviewError,
            configured = aiConfigured,
            onRefresh = onRefreshDayReview,
            onAsk = onAskDayDiet
        )
        

        // 5. 个人饮食规律 + 近 7 天周报
        if (weekReport != null && weekReport.hasContent) {
            WeekReportSummaryCard(
                report = weekReport,
                patterns = personalPatterns,
                hasNew = weekReportHasNew,
                onOpen = { onWeekReportSeen(); onOpenWeek() }
            )
        } else if (personalPatterns.isNotEmpty()) {
            PersonalPatternsCard(patterns = personalPatterns, onOpenWeek = onOpenWeek)
        }
    }
    ScrollProgressBar(
        scrollState = scrollState,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }

    detailMeal?.let { meal ->
        MealDetailDialog(
            meal = meal,
            avoidMemos = avoidMemos,
            onEdit = { onEditMeal(meal) },
            onUpdateJournal = onUpdateMealJournal?.let { cb -> { meta -> cb(meal, meta) } },
            onDismiss = { detailMeal = null }
        )
    }

    MealRecordMenu(
        showMenu = showRecordMenu,
        onDismissMenu = { showRecordMenu = false },
        history = scanHistory,
        waterCupMl = waterCupMl,
        mealRecognizing = mealRecognizing,
        mealTextError = mealTextError,
        onAddMeal = onAddMeal,
        onAddMealText = onAddMealText,
        onAddWater = onAddWater,
        onChangeCupMl = onChangeCupMl,
        onLogRecordAsMeal = onLogRecordAsMeal
    )

    deletingMeal?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMeal = null },
            title = { Text("删除这一餐？") },
            text = { Text("删除后无法恢复，对应食物照片也会一并移除。") },
            confirmButton = {
                TextButton(onClick = { onDeleteMeal(target); deletingMeal = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingMeal = null }) { Text("取消") } }
        )
    }

    }

private sealed class TimelineEntry(val at: Long) {
    class Meal(val meal: MealEntity, val prevMealAt: Long?) : TimelineEntry(meal.eatenAt)
    class Water(val water: WaterEntity) : TimelineEntry(water.at)
}

@Composable
private fun DietStructureCard(
    meals: List<MealEntity>,
    stats: MealDayStats.Stats,
    waterTodayMl: Int,
    dailyTarget: DailyNutritionTarget?,
    dietSchoolFit: DietSchoolDayReport?,
    onOpenDietSchool: (() -> Unit)?
) {
    val report = stats.report
    val warns = remember(report) { report.dimensions.filter { it.status == DietStatus.WARN } }
    val focus = remember(report) {
        (report.special + report.dimensions).firstOrNull { it.status == DietStatus.WARN }
    }
    var showDetail by remember(report) { mutableStateOf(false) }

    AppCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        elevated = false
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "今日营养与膳食结构",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "食物多样性 ${report.foodKinds}/${report.foodKindTarget} 种 · 饮水 ${waterTodayMl}ml",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBadge(
                text = when {
                    warns.isEmpty() && report.foodKinds > 0 -> "整体均衡"
                    warns.size == 1 -> "1 项待补"
                    warns.size >= 2 -> "${warns.size} 项待补"
                    else -> "仅饮水"
                },
                tone = when {
                    warns.isEmpty() -> StatusTone.SUCCESS
                    warns.size == 1 -> StatusTone.INFO
                    else -> StatusTone.WARNING
                }
            )
        }

        // 今日热量与三大宏量看板
        val dayNut = stats.nutrition
        if (dayNut != null && dayNut.kcal > 0) {
            Spacer(Modifier.height(Spacing.md))
            DailyNutritionDashboard(
                consumed = dayNut,
                kcalMin = stats.kcalMin ?: 0.0,
                kcalMax = stats.kcalMax ?: 0.0,
                target = dailyTarget
            )
            
        }

        focus?.let {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "先补：${it.title}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                it.advice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                if (showDetail) "收起明细" else "餐盘与十项明细",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                    .clickable { showDetail = !showDetail }
                    .padding(horizontal = Spacing.sm, vertical = 6.dp)
            )
        }
        if (showDetail) {
            val categoryCounts = remember(meals) {
                val counts = LinkedHashMap<String, Int>()
                meals.forEach { m ->
                    val decoded = runCatching { MealItemsCodec.decode(m.itemsJson) }.getOrNull() ?: return@forEach
                    decoded.foods.forEach { f -> counts[f.category] = (counts[f.category] ?: 0) + 1 }
                }
                counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
            }
            if (categoryCounts.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                DietPlateChart(counts = categoryCounts, totalKinds = report.foodKinds)
            }
            Spacer(Modifier.height(Spacing.sm))
            DietDimensionLegend(report.dimensions)
            warns.drop(if (focus in warns) 1 else 0).take(2).forEach { DietGapRow(it) }
            dietSchoolFit?.let { fit ->
                val schoolWarns = fit.gaps.filter { it.status == DietStatus.WARN }
                Text(
                    "相对「${fit.schoolTitle}」",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = Spacing.xs)
                        .then(if (onOpenDietSchool != null) Modifier.clickable(onClick = onOpenDietSchool) else Modifier)
                )
                if (schoolWarns.isEmpty()) {
                    Text("今天大体贴合。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    schoolWarns.take(2).forEach { g ->
                        DietGapRow(DietDimension(g.id, g.title, g.status, g.detail, g.advice))
                    }
                }
            }
        }
    }
}

@Composable
private fun NextMealCard(
    suggestion: NextMealSuggestion,
    onPlanWithAi: () -> Unit
) {
    EditorialNoteCard(
        containerColor = MaterialTheme.extraColors.editorialSurface
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(
                Icons.Filled.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.extraColors.warmAccent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                "下一餐 · ${suggestion.mealLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extraColors.warmAccent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onPlanWithAi,
                contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 0.dp)
            ) {
                Text("让 AI 配菜 ›", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            suggestion.headline,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (suggestion.example.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "可以直接照抄：${suggestion.example}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (suggestion.reason.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                suggestion.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealJournalTimelineCard(
    meal: MealEntity,
    prevMealAt: Long?,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onUpdateJournal: ((MealJournalMeta) -> Unit)? = null
) {
    val decoded = remember(meal.itemsJson) {
        runCatching { MealItemsCodec.decode(meal.itemsJson) }
            .getOrDefault(MealItemsCodec.Decoded(emptyList(), ""))
    }
    val nut = remember(meal) { meal.resolvedNutrition() }
    val burden = remember(meal.itemsJson, meal.kcalMid) { meal.glycemicBurden() }
    val timeText = remember(meal.eatenAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt))
    }
    val gapText = remember(meal.eatenAt, prevMealAt) {
        if (prevMealAt == null || meal.eatenAt <= prevMealAt) null
        else {
            val mins = (meal.eatenAt - prevMealAt) / 60_000L
            when {
                mins < 15 -> null
                mins < 60 -> "距上一餐 ${mins} 分钟"
                else -> {
                    val hrs = mins / 60.0
                    "距上一餐 ${String.format(Locale.US, "%.1f", hrs).removeSuffix(".0")} 小时"
                }
            }
        }
    }
    val hasPhoto = remember(meal.imagePath) { !ImagePaths.primary(meal.imagePath).isNullOrBlank() }
    val title = remember(decoded.foods) {
        decoded.foods.joinToString("、") { it.name }.ifBlank { "未命名餐食" }
    }
    val journal = decoded.journal
    var inlineFeelingsOpen by remember(meal.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val revealPx = with(density) { 76.dp.toPx() }
    val offset = remember(meal.id) { Animatable(0f) }
    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-revealPx, 0f)) }
    }

    Box(Modifier.fillMaxWidth()) {
        // 删除底层只在卡片被拖开时绘制，并裁成与卡片相同的圆角：静止时不会在圆角抗锯齿处透出红边。
        if (swipeRevealVisible(offset.value)) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(Radius.lgShape)
                    .background(MaterialTheme.colorScheme.error)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(76.dp)
                        .fillMaxHeight()
                        .clickable {
                            scope.launch { offset.snapTo(0f) }
                            onDelete()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.White)
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(drag, androidx.compose.foundation.gestures.Orientation.Horizontal, onDragStopped = {
                    scope.launch { offset.animateTo(if (offset.value < -revealPx / 2f) -revealPx else 0f) }
                })
        ) {
    AppCard(onClick = onOpen, contentPadding = Spacing.md) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            if (hasPhoto) {
                ScanThumbnail(
                    path = meal.imagePath,
                    size = 76.dp,
                    modifier = Modifier.clip(Radius.mdShape)
                )
            } else {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(Radius.mdShape)
                        .background(MaterialTheme.extraColors.editorialSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Restaurant,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${meal.mealType} · $timeText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (gapText != null) {
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            "· $gapText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "编辑",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "删除这一餐",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(Spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (nut != null && nut.kcal > 0) {
                        MiniJournalTag(
                            text = "约 ${nut.kcal.roundToInt()} kcal",
                            warm = false
                        )
                        if (nut.protein >= 5.0) {
                            MiniJournalTag(
                                text = "蛋白 ${nut.protein.roundToInt()}g",
                                warm = false
                            )
                        }
                    }
                    // 单餐升糖负担：只在能对上 GI 表且碳水估得出时显示，不猜。
                    burden.grade?.let { grade ->
                        val label = when (grade) {
                            com.nutrilens.engine.GlycemicGrade.LOW -> "升糖低"
                            com.nutrilens.engine.GlycemicGrade.MEDIUM -> "升糖中"
                            com.nutrilens.engine.GlycemicGrade.HIGH -> "升糖高"
                        }
                        MiniJournalTag(
                            text = label,
                            warm = grade == com.nutrilens.engine.GlycemicGrade.HIGH
                        )
                    }
                    if (journal.context.isNotBlank()) {
                        MiniJournalTag(text = journal.context, warm = false)
                    }
                    if (journal.satiety.isNotBlank()) {
                        MiniJournalTag(text = journal.satiety, warm = false)
                    }
                    journal.feelings.take(2).forEach { f ->
                        MiniJournalTag(text = f, warm = true)
                    }
                    if (onUpdateJournal != null) {
                        Text(
                            if (inlineFeelingsOpen) "收起体感" else if (journal.feelings.isEmpty()) "+ 记餐后体感" else "改体感",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.extraColors.warmAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radius.pill))
                                .background(MaterialTheme.extraColors.warmContainer.copy(alpha = 0.68f))
                                .clickable { inlineFeelingsOpen = !inlineFeelingsOpen }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    } else if (journal.isEmpty) {
                        Text(
                            "+ 记餐后体感",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.extraColors.warmAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radius.pill))
                                .background(MaterialTheme.extraColors.warmContainer.copy(alpha = 0.65f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // 行内直出常用餐后体感（Inline Editing，1 次点击即可标记，点击「更多」展开全部 6 项）
                if (onUpdateJournal != null) {
                    Spacer(Modifier.height(Spacing.xs))
                    AppDivider()
                    Spacer(Modifier.height(Spacing.xs))
                    val quickOpts = if (inlineFeelingsOpen) MealJournalMeta.FEELING_OPTIONS
                    else MealJournalMeta.FEELING_OPTIONS.take(4)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickOpts.forEach { opt ->
                            val selected = opt in journal.feelings
                            Text(
                                text = if (selected) "✓ $opt" else opt,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(Radius.pill))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        val next = if (selected) journal.feelings - opt else journal.feelings + opt
                                        onUpdateJournal(journal.copy(feelings = next))
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = if (inlineFeelingsOpen) "收起" else "更多…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.extraColors.warmAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radius.pill))
                                .background(MaterialTheme.extraColors.warmContainer.copy(alpha = 0.6f))
                                .clickable { inlineFeelingsOpen = !inlineFeelingsOpen }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (decoded.review.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        decoded.review,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
        }
    }
}

/** 左滑删除的红色底层是否需要绘制：只在卡片偏离原位时出现。 */
internal fun swipeRevealVisible(offsetPx: Float): Boolean = offsetPx < 0f

@Composable
private fun MiniJournalTag(text: String, warm: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (warm) MaterialTheme.extraColors.onWarmContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(
                if (warm) MaterialTheme.extraColors.warmContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
private fun WaterTimelineRow(water: WaterEntity) {
    val timeText = remember(water.at) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(water.at))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(57.dp)
            .clip(RoundedCornerShape(Radius.pill))
    ) {
        WaterWave(
            Modifier.matchParentSize(),
            fill = (water.ml / 500f).coerceIn(0.08f, 1f),
            phaseOffset = (water.at % 10_000L) / 10_000f
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "饮水 ${water.ml} ml",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                timeText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WaterWave(modifier: Modifier = Modifier, fill: Float = 0.5f, phaseOffset: Float = 0f) {
    val context = LocalContext.current
    val tilt = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val next = (event.values[0] / 1.6f).coerceIn(-1f, 1f)
                scope.launch { tilt.animateTo(next, tween(180)) }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    val transition = rememberInfiniteTransition(label = "water")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    val color = MaterialTheme.extraColors.info
    Canvas(modifier) {
        val h = size.height
        val w = size.width
        val level = (1f - fill).coerceIn(0.16f, 0.86f)
        fun wave(offset: Float, waves: Float, alpha: Float) {
            val path = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w) {
                    val slope = (x / w - 0.5f) * tilt.value * 0.34f
                    val y = h * (level + offset + slope + 0.07f * kotlin.math.sin((x / w * waves + phase + phaseOffset) * 6.2832f))
                    lineTo(x, y.coerceIn(2f, h - 2f))
                    x += 4f
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, color.copy(alpha = alpha))
        }
        wave(0.05f, 1.4f, 0.24f)
        wave(0f, 2.2f, 0.42f)
    }
}

@Composable
private fun DayReviewCard(
    text: String?,
    loading: Boolean,
    error: String?,
    configured: Boolean,
    onRefresh: () -> Unit,
    onAsk: (String) -> Unit
) {
    AppCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        elevated = false,
        accentGradientBorder = true
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AuroraThinkingOrb(size = 18.dp)
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "AI 陪伴小结",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (configured && !loading) {
                IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "重新点评",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        when {
            !configured -> Text(
                "配置 AI 后，会根据今天的饮食与餐后体感生成温和小结。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                AuroraThinkingOrb(size = 16.dp)
                Text("正在结合今日记录整理小结…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            !error.isNullOrBlank() -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRefresh, contentPadding = PaddingValues(0.dp)) { Text("重试") }
            }
            !text.isNullOrBlank() -> Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            else -> TextButton(onClick = onRefresh, contentPadding = PaddingValues(0.dp)) { Text("生成今日小结") }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            QuickAskPill("怎么补", Modifier.weight(1f)) { onAsk("improve") }
            QuickAskPill("配一餐", Modifier.weight(1f)) { onAsk("plan") }
            QuickAskPill("看趋势", Modifier.weight(1f)) { onAsk("trend") }
        }
    }
}

@Composable
private fun QuickAskPill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(Radius.pill),
        contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = 0.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun WeekReportSummaryCard(
    report: DietWeekReport,
    patterns: List<PersonalPattern>,
    hasNew: Boolean,
    onOpen: () -> Unit
) {
    AppCard(
        onClick = onOpen,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        elevated = false
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "近 7 天饮食规律与周报",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "已记录 ${report.recordedDays} 天 · 累计 ${report.totalFoodKinds} 种食物",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasNew) {
                StatusBadge(text = "新", tone = StatusTone.INFO)
                Spacer(Modifier.width(Spacing.xs))
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "查看周报",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (patterns.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            patterns.take(2).forEach { p ->
                PatternPreviewRow(p)
            }
        } else {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                report.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PersonalPatternsCard(
    patterns: List<PersonalPattern>,
    onOpenWeek: () -> Unit
) {
    AppCard(
        onClick = onOpenWeek,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        elevated = false
    ) {
        SectionHeader(title = "饮食规律")
        Spacer(Modifier.height(Spacing.xs))
        patterns.take(3).forEach { p -> PatternPreviewRow(p) }
    }
}

@Composable
private fun PatternPreviewRow(pattern: PersonalPattern) {
    val dotColor = when (pattern.tone) {
        PatternTone.GOOD -> MaterialTheme.colorScheme.primary
        PatternTone.WARN -> MaterialTheme.extraColors.warmAccent
        PatternTone.INFO -> MaterialTheme.extraColors.info
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Column(Modifier.weight(1f)) {
            Text(
                pattern.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                pattern.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pattern.tip.isNotBlank()) {
                Text(
                    "试试：${pattern.tip}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun FrequentCombosCard(
    combos: List<MealCombos.Combo>,
    onApply: (MealCombos.Combo) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, elevated = false) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("常吃组合", style = MaterialTheme.typography.titleMedium)
                Text("点一下直接复用常见搭配", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            combos.forEach { combo ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(Radius.smShape)
                        .clickable { onApply(combo) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(combo.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${combo.mealType} · 吃过 ${combo.count} 次",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("记一餐", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun DietSchoolEntryRow(
    fit: DietSchoolDayReport?,
    onOpen: () -> Unit
) {
    AppCard(
        contentPadding = Spacing.xs,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        elevated = false
    ) {
        SettingRow(
            title = "饮食模式",
            subtitle = fit?.schoolTitle ?: "选择参考的饮食流派",
            onClick = onOpen
        )
    }
}
