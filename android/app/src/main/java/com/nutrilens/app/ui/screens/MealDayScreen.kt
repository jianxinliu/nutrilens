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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.app.data.StoredReview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.GradientCta
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealWeekStats
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.MealLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MealDayScreen(
    meals: List<MealEntity>,
    target: DailyNutritionTarget,
    targetIsPersonalized: Boolean,
    dayReview: StoredReview?,
    dayReviewLoading: Boolean,
    dayReviewError: String?,
    mealReviews: Map<Long, StoredReview>,
    mealReviewLoading: Set<Long>,
    mealReviewError: String?,
    onRetryDayReview: () -> Unit,
    onReviewMeal: (MealEntity) -> Unit,
    onAddMeal: () -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit,
    avoidMemos: List<String> = emptyList(),
    weeklyMeals: List<MealEntity> = emptyList(),
    waterTodayMl: Int = 0,
    waterToday: List<WaterEntity> = emptyList(),
    onDeleteWater: (WaterEntity) -> Unit = {},
    combos: List<com.nutrilens.app.vm.MealCombos.Combo> = emptyList(),
    onApplyCombo: (com.nutrilens.app.vm.MealCombos.Combo) -> Unit = {},
    onOpenWeek: () -> Unit = {}
) {
    val consumed = meals.sumOf { it.kcalMid ?: 0.0 }
    val targetKcal = target.kcal
    val progress = if (targetKcal > 0) (consumed / targetKcal).toFloat().coerceIn(0f, 1f) else 0f
    val stats = MealDayStats.compute(meals)
    val weekBuckets = MealWeekStats.last7Days(
        weeklyMeals.map { it.eatenAt to Triple(it.kcalMid ?: 0.0, it.proteinG ?: 0.0, it.sodiumMg ?: 0.0) },
        System.currentTimeMillis()
    )
    val weekInsights = MealWeekStats.insights(weekBuckets, target)
    val weekMaxKcal = weekBuckets.maxOfOrNull { it.kcal } ?: 0.0
    val grouped = meals.sortedBy { it.eatenAt }.groupBy { it.mealType }
    val waterByType = waterToday.groupBy { mealTypeFor(it.at) }
    val typeOrder = listOf("早餐", "午餐", "晚餐", "加餐")
    val timelineTypes = typeOrder.filter { grouped.containsKey(it) || waterByType.containsKey(it) } +
        (grouped.keys + waterByType.keys).filter { it !in typeOrder }.distinct()
    var selectedMeal by remember { mutableStateOf<MealEntity?>(null) }

    selectedMeal?.let { meal ->
        AlertDialog(
            onDismissRequest = { selectedMeal = null },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { selectedMeal = null; onEditMeal(meal) }) { Text("编辑这一餐") }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { selectedMeal = null }) { Text("关闭") } },
            title = { Text("${meal.mealType} · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt))}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text("估算 ${meal.kcalMid?.toInt() ?: 0} 千卡 · 蛋白质 ${meal.proteinG?.toInt() ?: 0}g · 脂肪 ${meal.fatG?.toInt() ?: 0}g · 碳水 ${meal.carbG?.toInt() ?: 0}g")
                    val pKcal = (meal.proteinG ?: 0.0) * 4; val fKcal = (meal.fatG ?: 0.0) * 9; val cKcal = (meal.carbG ?: 0.0) * 4
                    val macroKcal = pKcal + fKcal + cKcal
                    if (macroKcal > 0.5) {
                        Text(
                            "供能比 蛋白 ${(pKcal / macroKcal * 100).toInt()}% · 脂肪 ${(fKcal / macroKcal * 100).toInt()}% · 碳水 ${(cKcal / macroKcal * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val names = runCatching {
                        val root = com.nutrilens.app.ai.MiniJson.parse(meal.itemsJson) as? Map<*, *> ?: emptyMap<Any?, Any?>()
                        val recognized = (root["items"] as? List<*>)?.mapNotNull { raw ->
                            (raw as? Map<*, *>)?.get("name") as? String
                        }.orEmpty()
                        val unmatched = (root["unmatchedNames"] as? List<*>)?.filterIsInstance<String>().orEmpty()
                        recognized + unmatched
                    }.getOrDefault(emptyList())
                    if (names.isNotEmpty()) Text("食物：${names.joinToString("、")}")
                    else Text("未保存可展示的食物项。")
                    val avoidHits = runCatching {
                        val root = com.nutrilens.app.ai.MiniJson.parse(meal.itemsJson) as? Map<*, *> ?: emptyMap<Any?, Any?>()
                        val items = (root["items"] as? List<*>).orEmpty()
                        items.mapNotNull { raw ->
                            val item = raw as? Map<*, *> ?: return@mapNotNull null
                            val name = item["name"] as? String ?: return@mapNotNull null
                            val category = (item["foodId"] as? String)?.let { com.nutrilens.app.vm.MealCatalog.resolve(it)?.category } ?: ""
                            AllergyAdvisor.hitReason(name, category, avoidMemos)?.let { "$name（$it）" }
                        }
                    }.getOrDefault(emptyList())
                    if (avoidHits.isNotEmpty()) {
                        Text(
                            "⚠ 忌口/过敏：${avoidHits.joinToString("、")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    mealReviews[meal.id]?.let { review ->
                        Text("AI 餐后点评", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(review.text, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (mealReviewLoading.contains(meal.id)) Text("AI 正在点评…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    mealReviewError?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.TextButton(onClick = { onReviewMeal(meal) }) { Text("重试点评") }
                    }
                    if (mealReviews[meal.id] == null && !mealReviewLoading.contains(meal.id)) {
                        androidx.compose.material3.TextButton(onClick = { onReviewMeal(meal) }) { Text("生成 AI 餐后点评") }
                    }
                    meal.imagePath?.let { com.nutrilens.app.ui.ScanImagePreview(path = it, modifier = Modifier.fillMaxWidth().height(180.dp)) }
                }
            }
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
            if (meals.isEmpty()) "记录第一餐后，这里会汇总今日能量和营养指标。"
            else "热量仅供参考，不构成医疗或营养建议",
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
                    subtitle = "拍照或描述，确认食物和份量后保存。"
                )
            }
            Spacer(Modifier.height(Spacing.md))
            GradientCta(
                title = "记录第一餐",
                subtitle = "拍照、描述或从相册选，吃的喝的都能记",
                icon = Icons.Filled.PhotoCamera,
                onClick = onAddMeal
            )
        } else {
            // 一、今日概览：能量 + 三大指标 + 饮水，合为一张卡
            AppCard {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("今日能量", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(Spacing.xxs))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                consumed.toInt().toString(),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                " / ${targetKcal.toInt()} 千卡",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusBadge(
                        text = if (meals.isEmpty()) "仅饮水" else "${(progress * 100).toInt()}% 完成",
                        tone = if (meals.isEmpty()) StatusTone.NEUTRAL else StatusTone.INFO
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    (if (targetIsPersonalized) "目标按个人资料估算" else "通用成人参考值（非个性化）") +
                        " · 剩余约 ${(targetKcal - consumed).coerceAtLeast(0.0).toInt()} 千卡",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (meals.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Spacer(Modifier.height(Spacing.md))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                        MacroStat("蛋白质", stats.proteinG, target.proteinGrams, "g", lowIsBetter = false, modifier = Modifier.weight(1f))
                        MacroStat("蔬菜", stats.vegGrams, MealDayStats.VEGETABLE_GUIDELINE_G, "g", lowIsBetter = false, modifier = Modifier.weight(1f))
                        MacroStat("钠", stats.sodiumMg, MealDayStats.SODIUM_LIMIT_MG, "mg", lowIsBetter = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "蔬菜按 300g/天、钠按 2000mg/天参考；均为粗略估算。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "今天只记录了饮水，补充一餐后会显示营养达成。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (waterTodayMl > 0) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "饮水约 $waterTodayMl ml（拍照识别自动记录）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(Spacing.md))
            GradientCta(
                title = "记录一餐",
                subtitle = "拍照、描述或从相册选，AI 会识别内容和份量",
                icon = Icons.Filled.PhotoCamera,
                onClick = onAddMeal
            )

            // 常吃组合：默认折叠；展开后固定高度内可滑，避免占满饮食页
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

            // 二、今天吃了什么：主内容，紧跟概览
            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(
                title = "今天吃了什么",
                subtitle = when {
                    meals.isEmpty() && waterToday.isEmpty() -> "还没有记录"
                    meals.isEmpty() -> "饮水 ${waterTodayMl} ml"
                    else -> "${meals.size} 餐" + (if (waterToday.isNotEmpty()) " · 饮水 ${waterTodayMl} ml" else "") + " · 共 ${consumed.toInt()} 千卡"
                }
            )
            Spacer(Modifier.height(Spacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                timelineTypes.forEach { type ->
                    Text(
                        type,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = Spacing.xs),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val entries: List<Pair<Long, Any>> =
                        (grouped[type]?.map { it.eatenAt to (it as Any) } ?: emptyList()) +
                            (waterByType[type]?.map { it.at to (it as Any) } ?: emptyList())
                    entries.sortedBy { it.first }.forEach { (_, item) ->
                        when (item) {
                            is WaterEntity -> WaterTimelineRow(item, onDelete = { onDeleteWater(item) })
                            is MealEntity -> MealTimelineCard(
                                meal = item,
                                review = mealReviews[item.id],
                                reviewLoading = mealReviewLoading.contains(item.id),
                                onClick = { selectedMeal = item; onOpenMeal(item) },
                                onDelete = { onDeleteMeal(item) }
                            )
                        }
                    }
                }
            }

            // 三、AI 今日点评：作为“洞察”，用底色与记录区分开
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
                    androidx.compose.material3.TextButton(onClick = onRetryDayReview, modifier = Modifier.padding(top = Spacing.xs)) {
                        Text(if (dayReviewError == null) "生成点评" else "重试")
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "仅发送已记录的食物与估算营养，不发送照片；内容交由你配置的 AI 服务商处理。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        // 四、近 7 天趋势：放在最后，作为参考
        if (weekBuckets.any { it.mealCount > 0 }) {
            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "近 7 天趋势", subtitle = "本地统计")
            Spacer(Modifier.height(Spacing.sm))
            AppCard(onClick = onOpenWeek) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Bottom) {
                    weekBuckets.forEach { bucket ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            val barHeight = if (weekMaxKcal > 0) (bucket.kcal / weekMaxKcal * 56).toInt() else 0
                            Box(Modifier.height(56.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    Modifier
                                        .width(18.dp)
                                        .height(barHeight.coerceAtLeast(if (bucket.mealCount > 0) 4 else 0).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (bucket.mealCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                            }
                            Spacer(Modifier.height(Spacing.xxs))
                            Text(bucket.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                weekInsights.forEach { insight ->
                    Text(
                        "· ${insight.text}",
                        style = MaterialTheme.typography.bodySmall,
                        color = when (insight.tone) {
                            MealWeekStats.Tone.WARN -> MaterialTheme.colorScheme.error
                            MealWeekStats.Tone.GOOD -> MaterialTheme.colorScheme.primary
                            MealWeekStats.Tone.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text("近 7 天基于已记录餐食的本地统计，仅供参考。点开看每天。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(Spacing.xxxl))
    }
}

private fun mealTypeFor(ts: Long): String {
    val hour = java.util.Calendar.getInstance().apply { timeInMillis = ts }.get(java.util.Calendar.HOUR_OF_DAY)
    return when (hour) { in 5..10 -> "早餐"; in 11..14 -> "午餐"; in 17..21 -> "晚餐"; else -> "加餐" }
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
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除饮水", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MealTimelineCard(
    meal: MealEntity,
    review: StoredReview?,
    reviewLoading: Boolean,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mealTitle(meal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text(" · ${meal.kcalMid?.toInt() ?: 0} 千卡", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (reviewLoading || review != null) {
                    Text(if (reviewLoading) "AI 点评生成中" else "已生成 AI 点评", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除餐食", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun MacroStat(label: String, current: Double, target: Double, unit: String, lowIsBetter: Boolean, modifier: Modifier = Modifier) {
    val ratio = if (target > 0) (current / target).toFloat() else 0f
    val over = ratio > 1f
    val barColor = if (lowIsBetter && over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.xxs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                current.toInt().toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (lowIsBetter && over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Text("/${target.toInt()}$unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp, start = 2.dp))
        }
        Spacer(Modifier.height(Spacing.xs))
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

private fun mealTitle(meal: MealEntity): String {
    val count = MealItemsCodec.decode(meal.itemsJson).foods.size
    return if (count > 0) "$count 项食物" else when (meal.mealType) {
        "早餐" -> "早餐记录"
        "午餐" -> "午餐记录"
        "晚餐" -> "晚餐记录"
        else -> "加餐记录"
    }
}
