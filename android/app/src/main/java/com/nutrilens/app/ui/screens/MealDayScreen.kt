package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.DailyNutritionDashboard
import com.nutrilens.app.ui.components.DietDimensionLegend
import com.nutrilens.app.ui.components.DietGapRow
import com.nutrilens.app.ui.components.DietPlateChart
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.MealDetailDialog
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealCombos
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealJournalMeta
import com.nutrilens.app.vm.resolvedNutrition
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietDimension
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
    onDeleteWater: (WaterEntity) -> Unit,
    onOpenWeek: () -> Unit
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
    val todayLabel = remember(now / 60_000L) {
        SimpleDateFormat("M 月 d 日 EEEE", Locale.CHINA).format(Date(now))
    }
    var detailMeal by remember { mutableStateOf<MealEntity?>(null) }
    var deletingMeal by remember { mutableStateOf<MealEntity?>(null) }
    var deletingWater by remember { mutableStateOf<WaterEntity?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
                    todayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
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
                subtitle = "到「首页」点「记录一餐」拍下食物、输入吃了什么，或在扫描包装食品后一键记入。记录后这里会呈现营养估算、照片时间轴与下一餐搭配建议。"
            )
            if (weekReport != null && weekReport.hasContent) {
                WeekReportSummaryCard(
                    report = weekReport,
                    patterns = personalPatterns,
                    hasNew = weekReportHasNew,
                    onOpen = { onWeekReportSeen(); onOpenWeek() }
                )
            }
            if (onOpenDietSchool != null) {
                DietSchoolEntryRow(dietSchoolFit, onOpenDietSchool)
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
                        onDelete = { deletingMeal = entry.meal }
                    )
                    is TimelineEntry.Water -> WaterTimelineRow(
                        water = entry.water,
                        onDelete = { deletingWater = entry.water }
                    )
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

        // 6. 常吃组合（折叠）
        if (combos.isNotEmpty()) {
            FrequentCombosCard(combos = combos, onApply = onApplyCombo)
        }

        // 7. 饮食模式入口
        if (onOpenDietSchool != null) {
            DietSchoolEntryRow(dietSchoolFit, onOpenDietSchool)
        }

        Spacer(Modifier.height(Spacing.lg))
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

    deletingWater?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingWater = null },
            title = { Text("删除这条饮水记录？") },
            text = { Text("将减去 ${target.ml} ml。") },
            confirmButton = {
                TextButton(onClick = { onDeleteWater(target); deletingWater = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingWater = null }) { Text("取消") } }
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
    val specialWarns = remember(report) { report.special.filter { it.status == DietStatus.WARN } }
    val categoryCounts = remember(meals) {
        val counts = LinkedHashMap<String, Int>()
        meals.forEach { m ->
            val decoded = runCatching { MealItemsCodec.decode(m.itemsJson) }.getOrNull() ?: return@forEach
            decoded.foods.forEach { f -> counts[f.category] = (counts[f.category] ?: 0) + 1 }
        }
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    AppCard {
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
            if (dailyTarget == null) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "在「咨询」或「我的记忆」里记录身高体重与目标，即可换算你的专属热量与蛋白预算。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (categoryCounts.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            AppDivider()
            Spacer(Modifier.height(Spacing.md))
            DietPlateChart(counts = categoryCounts, totalKinds = report.foodKinds)
        }

        Spacer(Modifier.height(Spacing.md))
        DietDimensionLegend(report.dimensions)

        if (specialWarns.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "特别关注",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            specialWarns.forEach { d -> DietGapRow(d) }
        }
        if (warns.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.xs))
            warns.take(3).forEach { d -> DietGapRow(d) }
        }
        if (dietSchoolFit != null) {
            val schoolWarns = dietSchoolFit.gaps.filter { it.status == DietStatus.WARN }
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.xs))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.sm))
                    .then(if (onOpenDietSchool != null) Modifier.clickable(onClick = onOpenDietSchool) else Modifier)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "相对「${dietSchoolFit.schoolTitle}」",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (onOpenDietSchool != null) {
                    Text(
                        "切换",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "切换饮食模式",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (schoolWarns.isEmpty()) {
                Text(
                    "今天的吃法与这个模式大体贴合。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                schoolWarns.take(2).forEach { g ->
                    DietGapRow(DietDimension(g.id, g.title, g.status, g.detail, g.advice))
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
    onDelete: () -> Unit
) {
    val decoded = remember(meal.itemsJson) {
        runCatching { MealItemsCodec.decode(meal.itemsJson) }
            .getOrDefault(MealItemsCodec.Decoded(emptyList(), ""))
    }
    val nut = remember(meal) { meal.resolvedNutrition() }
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
                            contentDescription = "删除",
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
                    if (journal.context.isNotBlank()) {
                        MiniJournalTag(text = journal.context, warm = false)
                    }
                    if (journal.satiety.isNotBlank()) {
                        MiniJournalTag(text = journal.satiety, warm = false)
                    }
                    journal.feelings.take(2).forEach { f ->
                        MiniJournalTag(text = f, warm = true)
                    }
                    if (journal.isEmpty) {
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
private fun WaterTimelineRow(
    water: WaterEntity,
    onDelete: () -> Unit
) {
    val timeText = remember(water.at) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(water.at))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Radius.mdShape)
            .background(MaterialTheme.extraColors.infoContainer.copy(alpha = 0.45f))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.extraColors.infoContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.WaterDrop,
                contentDescription = null,
                tint = MaterialTheme.extraColors.info,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(Spacing.sm))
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
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "删除饮水",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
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
    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(Spacing.xs))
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
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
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
    AppCard(onClick = onOpen) {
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
    AppCard(onClick = onOpenWeek) {
        SectionHeader(title = "发现你的饮食规律", subtitle = "结合近 7 天食物、情境与体感")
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
    AppCard {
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
    AppCard(contentPadding = Spacing.xs) {
        SettingRow(
            title = "饮食模式",
            subtitle = fit?.schoolTitle ?: "选择参考的饮食流派",
            onClick = onOpen
        )
    }
}
