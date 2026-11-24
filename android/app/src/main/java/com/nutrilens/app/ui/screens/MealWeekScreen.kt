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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.DestructiveConfirmDialog
import com.nutrilens.app.ui.components.DietDimensionRow
import com.nutrilens.app.ui.components.DietStatusDot
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.MealDetailDialog
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealJournalMeta
import com.nutrilens.app.vm.MealWeekStats
import com.nutrilens.app.vm.resolvedNutrition
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.PatternTone
import com.nutrilens.engine.PersonalPattern
import kotlin.math.roundToInt

/**
 * 近 7 天周视图与个人规律报告：汇总日均估算热量/蛋白、发现个人饮食-体感关联、按天展开查看照片与每餐记录。
 */
@Composable
fun MealWeekScreen(
    days: List<MealWeekStats.DayDetail>,
    weekReport: DietWeekReport? = null,
    patterns: List<PersonalPattern> = emptyList(),
    dailyTarget: DailyNutritionTarget? = null,
    streakDays: Int = 0,
    avoidMemos: List<String> = emptyList(),
    onBack: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onUpdateMealJournal: ((MealEntity, MealJournalMeta) -> Unit)? = null,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val recorded = remember(days) { days.filter { it.mealCount > 0 } }
    val estimatedDays = remember(recorded) { recorded.filter { (it.nutrition?.kcal ?: 0.0) > 0 } }
    val avgKcal = remember(estimatedDays) {
        if (estimatedDays.isEmpty()) 0 else (estimatedDays.sumOf { it.nutrition?.kcal ?: 0.0 } / estimatedDays.size).roundToInt()
    }
    val avgProtein = remember(estimatedDays) {
        if (estimatedDays.isEmpty()) 0 else (estimatedDays.sumOf { it.nutrition?.protein ?: 0.0 } / estimatedDays.size).roundToInt()
    }
    var expanded by rememberSaveable { mutableStateOf<String?>(recorded.lastOrNull()?.dateKey) }
    var detailMeal by remember { mutableStateOf<MealEntity?>(null) }

    detailMeal?.let { meal ->
        MealDetailDialog(
            meal = meal,
            avoidMemos = avoidMemos,
            onEdit = { onEditMeal(meal) },
            onUpdateJournal = onUpdateMealJournal?.let { cb -> { meta -> cb(meal, meta) } },
            onDismiss = { detailMeal = null }
        )
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "近 7 天周报", subtitle = "趋势、规律与每天记录", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap)
        ) {
            AppCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "近 7 天记录了 ${recorded.size} 天",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (recorded.isEmpty()) "这 7 天还没有记录"
                            else buildString {
                                append("共 ${recorded.sumOf { it.mealCount }} 餐")
                                if (weekReport != null && weekReport.totalFoodKinds > 0) {
                                    append(" · ${weekReport.totalFoodKinds} 种食物")
                                }
                                if (streakDays >= 2) append(" · 连记 $streakDays 天")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (avgKcal > 0) {
                    Spacer(Modifier.height(Spacing.md))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        WeekMetricPill(
                            label = "日均热量",
                            value = "$avgKcal kcal",
                            sub = dailyTarget?.let { "目标 ${it.kcal.roundToInt()}" },
                            modifier = Modifier.weight(1f)
                        )
                        WeekMetricPill(
                            label = "日均蛋白",
                            value = "${avgProtein} g",
                            sub = dailyTarget?.let { "目标 ${it.proteinGrams.roundToInt()}g" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (weekReport != null && weekReport.hasContent) {
                    if (weekReport.highlights.isNotEmpty() || weekReport.tips.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.md))
                        AppDivider()
                        Spacer(Modifier.height(Spacing.sm))
                        weekReport.highlights.forEach { h ->
                            Text("· $h", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        weekReport.tips.forEach { t ->
                            Text("· 下周试试：$t", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (patterns.isNotEmpty()) {
                EditorialNoteCard(containerColor = MaterialTheme.extraColors.editorialSurface) {
                    Text(
                        "发现你的个人规律",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    patterns.forEach { p ->
                        val dotColor = when (p.tone) {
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
                                Text(p.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(p.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (p.tip.isNotBlank()) {
                                    Text("建议：${p.tip}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            if (recorded.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Edit,
                    title = "还没有可看的记录",
                    subtitle = "从首页记几餐后，这里会按天汇总趋势与规律。"
                )
            } else {
                SectionHeader(title = "每天明细", subtitle = "点一天展开结构评估与餐食照片")
                days.forEach { day ->
                    DayRow(
                        day = day,
                        expanded = expanded == day.dateKey,
                        onToggle = { expanded = if (expanded == day.dateKey) null else day.dateKey },
                        onOpenMeal = { detailMeal = it; onOpenMeal(it) },
                        onEditMeal = onEditMeal,
                        onDeleteMeal = onDeleteMeal
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

@Composable
private fun WeekMetricPill(
    label: String,
    value: String,
    sub: String?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(Radius.mdShape)
            .background(MaterialTheme.extraColors.editorialSurface)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (!sub.isNullOrBlank()) {
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun DayRow(
    day: MealWeekStats.DayDetail,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val hasMeals = day.mealCount > 0
    var pendingDelete by remember { mutableStateOf<MealEntity?>(null) }
    AppCard(contentPadding = Spacing.md, onClick = if (hasMeals) onToggle else null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(56.dp)) {
                Text(day.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (hasMeals) "${day.mealCount} 餐" else "未记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (hasMeals) day.foods.map { it.name }.distinct().take(8).joinToString("、")
                    else "没有记录",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2
                )
                if (hasMeals) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        buildString {
                            val dayNut = day.nutrition
                            if (dayNut != null && dayNut.kcal > 0) {
                                append("约 ${dayNut.kcal.roundToInt()} kcal · 蛋白 ${dayNut.protein.roundToInt()}g")
                            } else if (day.categories.isNotEmpty()) {
                                append(day.categories.joinToString(" · "))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(Spacing.xxs))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        day.report.dimensions.forEach { d -> DietStatusDot(d.status) }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (day.report.hasWarn) "${day.report.warnCount} 项待补" else "结构良好",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (expanded && hasMeals) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.xs))
            day.report.dimensions.forEach { DietDimensionRow(it, showAdvice = true) }
            if (day.report.special.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text("特别关注", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                day.report.special.forEach { DietDimensionRow(it, showAdvice = true) }
            }
            Spacer(Modifier.height(Spacing.xs))
            AppDivider()
            Spacer(Modifier.height(Spacing.xs))
            day.meals.forEach { meal ->
                val decoded = runCatching { MealItemsCodec.decode(meal.itemsJson) }
                    .getOrDefault(MealItemsCodec.Decoded(emptyList(), ""))
                val names = decoded.foods.joinToString("、") { it.name }
                val nut = meal.resolvedNutrition()
                val hasPhoto = !ImagePaths.primary(meal.imagePath).isNullOrBlank()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMeal(meal) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    if (hasPhoto) {
                        ScanThumbnail(path = meal.imagePath, size = 44.dp, modifier = Modifier.clip(Radius.smShape))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Text(meal.mealType, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (nut != null && nut.kcal > 0) {
                                Text("约 ${nut.kcal.roundToInt()} kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (names.isNotBlank()) {
                            Text(names, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (decoded.journal.shortSummary().isNotBlank()) {
                            Text(decoded.journal.shortSummary(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extraColors.warmAccent, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { onEditMeal(meal) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { pendingDelete = meal }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    pendingDelete?.let { meal ->
        val names = runCatching {
            MealItemsCodec.decode(meal.itemsJson).foods.joinToString("、") { it.name }
        }.getOrDefault("")
        DestructiveConfirmDialog(
            title = "删除这一餐？",
            text = buildString {
                append(meal.mealType)
                if (names.isNotBlank()) append("：").append(names)
                append("\n照片与 AI 点评会一并删除，无法恢复。")
            },
            confirmText = "删除",
            onConfirm = { onDeleteMeal(meal) },
            onDismiss = { pendingDelete = null }
        )
    }
}
