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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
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
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.StoredReview
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.DestructiveConfirmDialog
import com.nutrilens.app.ui.components.DietDimensionLegend
import com.nutrilens.app.ui.components.DietGapRow
import com.nutrilens.app.ui.components.DietPlateChart
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.GradientCta
import com.nutrilens.app.ui.components.MealDetailDialog
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MealCombos
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealWeekStats
import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.DietSchoolDayReport
import com.nutrilens.engine.DietSchoolGap
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.SpecialGroup
import com.nutrilens.app.ai.MealCategories
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 饮食页：只看「今天吃了什么、吃得怎么样」。
 * 不展示热量、营养素或份量数字；数据来自模型一次识别出的食物名 + 大致分类 + 定性评价。
 */
@Composable
fun MealDayScreen(
    meals: List<MealEntity>,
    dayReview: StoredReview?,
    dayReviewLoading: Boolean,
    dayReviewError: String?,
    onRetryDayReview: () -> Unit,
    onAddMeal: () -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit,
    avoidMemos: List<String> = emptyList(),
    weeklyMeals: List<MealEntity> = emptyList(),
    waterTodayMl: Int = 0,
    waterToday: List<WaterEntity> = emptyList(),
    onDeleteWater: (WaterEntity) -> Unit = {},
    waterCupMl: Int = 250,
    onAddWater: () -> Unit = {},
    onChangeCupMl: (Int) -> Unit = {},
    combos: List<MealCombos.Combo> = emptyList(),
    onApplyCombo: (MealCombos.Combo) -> Unit = {},
    dietGroups: Set<SpecialGroup> = emptySet(),
    onOpenWeek: () -> Unit = {},
    onAskDiet: (String) -> Unit = {},
    weekReport: DietWeekReport? = null,
    weekReportIsFresh: Boolean = false,
    onWeekReportSeen: () -> Unit = {},
    dietSchools: List<AdvisorKnowledgeEntry> = emptyList(),
    dietSchoolId: String = "mediterranean",
    dietSchoolFit: DietSchoolDayReport? = null,
    onOpenDietSchool: (String) -> Unit = {}
) {
    val currentSchoolTitle = dietSchools.firstOrNull { it.id == dietSchoolId }?.title
        ?: dietSchoolFit?.schoolTitle
        ?: "地中海饮食"
    val stats = MealDayStats.compute(meals, waterTodayMl, dietGroups, System.currentTimeMillis())
    val weekDays = MealWeekStats.byDay(weeklyMeals, System.currentTimeMillis(), dietGroups)
    val weekInsights = MealWeekStats.insights(weekDays)
    val report = weekReport ?: MealWeekStats.weekReport(weekDays)
    // 时间线纯按时间排；餐次标签仍写在卡片/详情里，供「规律进餐」引擎使用。
    val timelineEntries: List<Pair<Long, Any>> =
        meals.map { it.eatenAt to (it as Any) } + waterToday.map { it.at to (it as Any) }
    val timelineSorted = timelineEntries.sortedBy { it.first }
    var selectedMeal by remember { mutableStateOf<MealEntity?>(null) }
    // 删除先确认：餐食会连带删掉照片与 AI 点评，饮水记录删掉也无法找回
    var pendingMealDelete by remember { mutableStateOf<MealEntity?>(null) }
    var pendingWaterDelete by remember { mutableStateOf<WaterEntity?>(null) }
    var showCupDialog by remember { mutableStateOf(false) }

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

    pendingMealDelete?.let { meal ->
        DestructiveConfirmDialog(
            title = "删除这条餐食记录？",
            text = "照片与 AI 点评会一并删除，无法恢复。",
            confirmText = "删除",
            onConfirm = { onDeleteMeal(meal) },
            onDismiss = { pendingMealDelete = null }
        )
    }
    pendingWaterDelete?.let { water ->
        DestructiveConfirmDialog(
            title = "删除这条饮水记录？",
            text = "删除后今天的饮水量会相应减少，无法恢复。",
            confirmText = "删除",
            onConfirm = { onDeleteWater(water) },
            onDismiss = { pendingWaterDelete = null }
        )
    }

    selectedMeal?.let { meal ->
        MealDetailDialog(
            meal = meal,
            avoidMemos = avoidMemos,
            onEdit = { onEditMeal(meal) },
            onDismiss = { selectedMeal = null }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Text("饮食 · 今日", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Spacing.xs))
        Text("今天吃了什么", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(
            // 来源按最近一餐还原：文字记录、常吃组合不该被说成看图识别
            if (meals.isEmpty()) "记录第一餐后，这里会整理你吃了什么。"
            else com.nutrilens.app.vm.TrustOrigin.fromStoredSource(meals.last().source)?.badgeText
                ?: "今天记了 ${meals.size} 餐",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Spacing.lg))

        val isEmptyDay = meals.isEmpty() && waterToday.isEmpty()
        if (isEmptyDay) {
            AppCard {
                EmptyState(
                    icon = Icons.Filled.Restaurant,
                    title = "今天还没有记录",
                    subtitle = "拍照或描述，AI 识别出食物和分类后保存。"
                )
            }
            Spacer(Modifier.height(Spacing.md))
            GradientCta(
                title = "记录第一餐",
                subtitle = "拍照、描述或从相册选，吃的喝的都能记",
                icon = Icons.Filled.PhotoCamera,
                onClick = onAddMeal
            )
            WaterQuickRow(waterCupMl, onAddWater) { showCupDialog = true }
        } else {
            // 一、膳食结构：多样性 + 9 个维度 + 特定人群关注
            val report = stats.report
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("膳食结构", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            if (meals.isEmpty()) "仅饮水" else "${report.foodKinds} 种食物",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    StatusBadge(
                        text = when {
                            meals.isEmpty() -> "待补充"
                            !report.hasWarn -> "结构不错"
                            else -> "有需注意"
                        },
                        tone = when {
                            meals.isEmpty() -> StatusTone.NEUTRAL
                            !report.hasWarn -> StatusTone.SUCCESS
                            else -> StatusTone.WARNING
                        }
                    )
                }
                if (meals.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "每天推荐 12 种以上食物，今天 ${report.foodKinds} 种。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    val plateCounts = MealCategories.ALL
                        .map { c -> c to stats.foods.count { it.category == c } }
                        .filter { it.second > 0 }
                    DietPlateChart(plateCounts, report.foodKinds)
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        "按食物种类计数，不代表份量或热量。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(Spacing.lg))
                    DietDimensionLegend(report.dimensions)

                    if (report.special.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.lg))
                        Text(
                            "特别关注 · ${dietGroups.joinToString("、") { com.nutrilens.engine.DietGroupRules.label(it) }}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        // 特定人群只列需注意项，良好项已在色点图例体现
                        val specialGaps = report.special.filter { it.status != DietStatus.GOOD }
                        if (specialGaps.isEmpty()) {
                            Text(
                                "相关关注点今天大体可以。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            specialGaps.forEach { DietGapRow(it) }
                        }
                    }

                    // tips 与 WARN 维度同序（引擎最多给 3 条），按 id 对齐后展示
                    val gaps = report.dimensions.filter { it.status == DietStatus.WARN }
                    val tipById = gaps.map { it.id }.zip(report.tips).toMap()
                    Spacer(Modifier.height(Spacing.lg))
                    if (gaps.isEmpty()) {
                        Text(
                            "各维度大体良好，继续保持。",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            "需要补的",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        gaps.forEach { gap ->
                            DietGapRow(gap, tip = tipById[gap.id])
                        }
                    }

                    dietSchoolFit?.let { fit ->
                        // gaps 已在引擎侧过滤掉 GOOD；这里只把 WARN 展开成条目，INFO 仅体现在 summary 里
                        val warnGaps = fit.gaps.filter { it.status == DietStatus.WARN }
                        if (fit.gaps.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.lg))
                            Text(
                                "相对「${fit.schoolTitle}」",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(Spacing.xxs))
                            Text(
                                fit.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (warnGaps.isNotEmpty()) {
                                Spacer(Modifier.height(Spacing.xs))
                                warnGaps.take(3).forEach { gap -> SchoolGapRow(gap) }
                            }
                            TextButton(onClick = { onOpenDietSchool(fit.schoolId) }) {
                                Text("了解这个模式")
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "今天只记录了饮水，补充一餐后会显示膳食结构。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (waterTodayMl > 0) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "饮水约 $waterTodayMl ml（拍照或手动记录）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(Spacing.md))
            GradientCta(
                title = "记录一餐",
                subtitle = "拍照、描述或从相册选，吃的喝的都能记",
                icon = Icons.Filled.PhotoCamera,
                onClick = onAddMeal
            )
            WaterQuickRow(waterCupMl, onAddWater) { showCupDialog = true }
            // 常吃组合：默认折叠
            if (combos.isNotEmpty()) {
                var combosExpanded by remember { mutableStateOf(false) }
                Spacer(Modifier.height(Spacing.lg))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { combosExpanded = !combosExpanded }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("常吃组合", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            if (combosExpanded) "点一项再记一次" else "${combos.size} 组 · 点开选用",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        if (combosExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (combosExpanded) "收起" else "展开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (combosExpanded) {
                    Spacer(Modifier.height(Spacing.sm))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        combos.forEach { combo ->
                            AppCard(contentPadding = Spacing.sm, onClick = { onApplyCombo(combo) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(combo.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(
                                            "${combo.mealType} · ${combo.count} 次",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text("再记", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            // 二、今天吃了什么：时间线
            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(
                title = "今天吃了什么",
                subtitle = when {
                    meals.isEmpty() && waterToday.isEmpty() -> "还没有记录"
                    meals.isEmpty() -> "饮水 ${waterTodayMl} ml"
                    else -> "${meals.size} 餐" + (if (waterToday.isNotEmpty()) " · 饮水 ${waterTodayMl} ml" else "")
                }
            )
            Spacer(Modifier.height(Spacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (timelineSorted.isEmpty()) {
                    Text(
                        "还没有记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    timelineSorted.forEach { (_, item) ->
                        when (item) {
                            is WaterEntity -> WaterTimelineRow(item, onDelete = { pendingWaterDelete = item })
                            is MealEntity -> MealTimelineCard(
                                meal = item,
                                onClick = { selectedMeal = item; onOpenMeal(item) },
                                onDelete = { pendingMealDelete = item }
                            )
                        }
                    }
                }
            }

            // 三、AI 今日点评
            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "AI 今日点评")
            Spacer(Modifier.height(Spacing.sm))
            AppCard(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                when {
                    dayReviewLoading -> Text("正在整理今天的餐食记录…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    dayReview != null -> Text(dayReview.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    dayReviewError != null -> Text(dayReviewError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    else -> Text("根据今天已记录的餐食生成简短总结", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                if (!dayReviewLoading && (dayReview == null || dayReviewError != null)) {
                    TextButton(onClick = onRetryDayReview, modifier = Modifier.padding(top = Spacing.xs)) {
                        Text(if (dayReviewError == null) "生成点评" else "重试")
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    TextButton(onClick = { onAskDiet("improve") }) { Text("怎么补") }
                    TextButton(onClick = { onAskDiet("plan") }) { Text("配一餐") }
                    TextButton(onClick = { onAskDiet("trend") }) { Text("看趋势") }
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "仅发送已记录的食物名称与分类，不发送照片；内容交由你配置的 AI 服务商处理。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // 四、近 7 天周报（静默，满 7 天标「新」）
        if (report.hasContent) {
            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(
                title = "近 7 天周报",
                subtitle = if (weekReportIsFresh) "新周报 · 本地汇总，不推送" else "本地汇总，不推送"
            )
            Spacer(Modifier.height(Spacing.sm))
            AppCard(onClick = {
                onWeekReportSeen()
                onOpenWeek()
            }) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "记了 ${report.recordedDays} 天 · 约 ${report.totalFoodKinds} 种食物",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (weekReportIsFresh) {
                        StatusBadge(text = "新", tone = StatusTone.INFO)
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(report.summary, style = MaterialTheme.typography.bodyMedium)
                if (report.highlights.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("亮点", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    report.highlights.forEach {
                        Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (report.concerns.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("需注意", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    report.concerns.forEach {
                        Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (report.tips.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text("下周可以这样补", style = MaterialTheme.typography.labelMedium)
                    report.tips.forEach {
                        Text("· $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    weekDays.forEach { day ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (day.mealCount > 0) "${day.mealCount}" else "·",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (day.mealCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(day.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (weekInsights.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    weekInsights.take(2).forEach { insight ->
                        Text(
                            "· ${insight.text}",
                            style = MaterialTheme.typography.labelSmall,
                            color = when (insight.tone) {
                                MealWeekStats.Tone.WARN -> MaterialTheme.colorScheme.error
                                MealWeekStats.Tone.GOOD -> MaterialTheme.colorScheme.primary
                                MealWeekStats.Tone.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text("点开看每天吃了什么与各维度详情。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(Spacing.xl))
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "饮食模式",
                subtitle = currentSchoolTitle,
                onClick = { onOpenDietSchool(dietSchoolId) }
            )
        }
        Spacer(Modifier.height(Spacing.xxxl))
        // 底部导航叠在内容之上，末尾再留一段导航栏高度，避免周报最后一行被压住
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun WaterTimelineRow(water: WaterEntity, onDelete: () -> Unit) {
    AppCard(contentPadding = Spacing.sm) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.LocalDrink,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp).padding(end = Spacing.xs)
            )
            Text("饮水 ${water.ml} ml", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(water.at)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除饮水", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MealTimelineCard(
    meal: MealEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    AppCard(onClick = onClick, contentPadding = Spacing.sm) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = Spacing.sm, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f).padding(start = Spacing.sm)) {
                Text(mealTitle(meal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val catText = runCatching {
                    MealItemsCodec.decode(meal.itemsJson).foods.map { it.category }.distinct().joinToString(" · ")
                }.getOrDefault("")
                val meta = listOf(meal.mealType, catText).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除餐食", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
            }
        }
    }
}

private fun mealTitle(meal: MealEntity): String {
    val names = runCatching { MealItemsCodec.decode(meal.itemsJson).foods.map { it.name } }.getOrDefault(emptyList())
    return if (names.isNotEmpty()) names.joinToString("、") else when (meal.mealType) {
        "早餐" -> "早餐记录"
        "午餐" -> "午餐记录"
        "晚餐" -> "晚餐记录"
        else -> "加餐记录"
    }
}

/**
 * 喝水不必拍照：一杯水是一天里最高频的动作，给一键记录，杯量可在旁边改。
 * 无餐食的日子也要能记录，所以空态与非空态共用这一行。
 */
@Composable
private fun WaterQuickRow(cupMl: Int, onAddWater: () -> Unit, onChangeCupMl: () -> Unit) {
    Spacer(Modifier.height(Spacing.sm))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onAddWater) { Text("喝一杯 ${cupMl}ml") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onChangeCupMl) { Text("改杯量") }
    }
}

@Composable
private fun SchoolGapRow(gap: DietSchoolGap) {
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
        Text(
            gap.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (gap.status == DietStatus.WARN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        val body = gap.advice.ifBlank { gap.detail }
        if (body.isNotBlank()) {
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
