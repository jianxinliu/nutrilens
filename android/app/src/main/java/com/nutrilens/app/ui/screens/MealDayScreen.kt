package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.MealLog
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.StoredReview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.app.vm.MealWeekStats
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
    weeklyMeals: List<MealEntity> = emptyList()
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
                            val category = (item["foodId"] as? String)?.let { MealLog.resolveFood(it)?.category } ?: ""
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

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = Spacing.screenH)) {
        Spacer(Modifier.height(Spacing.lg))
        Text("今日饮食", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text("按餐次查看记录 · 热量仅供参考，不构成医疗或营养建议", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.lg))
        AppCard {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("今日能量", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(Spacing.xs))
                    Text("${consumed.toInt()} / ${targetKcal.toInt()} 千卡", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(Spacing.md))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                if (targetIsPersonalized) "目标按已保存的个人资料估算 · 剩余约 ${(targetKcal - consumed).coerceAtLeast(0.0).toInt()} 千卡"
                else "通用成人参考值（非个性化）· 剩余约 ${(targetKcal - consumed).coerceAtLeast(0.0).toInt()} 千卡",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(Spacing.md))
        AppCard {
            Text("营养达成", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(Spacing.xs))
            AttainmentBar("蛋白质", stats.proteinG, target.proteinGrams, "g", lowIsBetter = false)
            AttainmentBar("蔬菜", stats.vegGrams, MealDayStats.VEGETABLE_GUIDELINE_G, "g", lowIsBetter = false)
            AttainmentBar("钠", stats.sodiumMg, MealDayStats.SODIUM_LIMIT_MG, "mg", lowIsBetter = true)
            Spacer(Modifier.height(Spacing.xxs))
            Text("蔬菜按 300g/天、钠按 2000mg/天参考；均为粗略估算。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.md))
        AppCard {
            Text("近 7 天", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(Spacing.sm))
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
            Spacer(Modifier.height(Spacing.sm))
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
            Text("近 7 天基于已记录餐食的本地统计，仅供参考。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.md))
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI 今日点评", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(Spacing.xs))
                    when {
                        dayReviewLoading -> Text("正在整理今天的餐食记录…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        dayReview != null -> Text(dayReview.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        dayReviewError != null -> Text(dayReviewError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        meals.isEmpty() -> Text("记录餐食后生成当天总结", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Text("根据今天已记录的餐食生成简短总结", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!dayReviewLoading && meals.isNotEmpty() && dayReview == null) {
                    androidx.compose.material3.TextButton(onClick = onRetryDayReview) { Text(if (dayReviewError == null) "生成" else "重试") }
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Text("仅发送已记录的食物与估算营养，不发送照片；内容会交由你配置的 AI 服务商处理。点评仅供参考，不构成医疗或营养建议。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton(text = "拍照记录一餐", onClick = onAddMeal, icon = Icons.Filled.Add)
        Spacer(Modifier.height(Spacing.lg))
        SectionHeader(title = "餐食时间线", subtitle = "${meals.size} 餐")
        Spacer(Modifier.height(Spacing.xs))
        if (meals.isEmpty()) {
            AppCard {
                EmptyState(
                    icon = Icons.Filled.Restaurant,
                    title = "今天还没有餐食记录",
                    subtitle = "记录一餐，逐步了解每日饮食",
                    action = { PrimaryButton(text = "添加第一餐", onClick = onAddMeal) }
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.sm), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Spacing.xxxl)) {
                grouped.forEach { (type, group) ->
                    item(key = "header-$type") {
                        Text(type, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xs), color = MaterialTheme.colorScheme.onSurface)
                    }
                    items(group, key = { it.id }) { meal ->
                        MealTimelineCard(
                            meal = meal,
                            review = mealReviews[meal.id],
                            reviewLoading = mealReviewLoading.contains(meal.id),
                            onClick = { selectedMeal = meal; onOpenMeal(meal) },
                            onDelete = { onDeleteMeal(meal) }
                        )
                    }
                }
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
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = Spacing.md, vertical = Spacing.sm), contentAlignment = Alignment.Center) {
                Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                Text(mealTitle(meal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                Text("${meal.kcalMid?.toInt() ?: 0} 千卡", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (reviewLoading || review != null) {
                    Text(if (reviewLoading) "AI 点评生成中" else "已生成 AI 点评", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "删除餐食", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun AttainmentBar(label: String, current: Double, target: Double, unit: String, lowIsBetter: Boolean) {
    val ratio = if (target > 0) (current / target).toFloat() else 0f
    val over = ratio > 1f
    val barColor = if (lowIsBetter && over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.padding(vertical = Spacing.xxs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${current.toInt()}$unit / ${target.toInt()}$unit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.xxs))
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

private fun mealTitle(meal: MealEntity): String {
    val count = com.nutrilens.app.vm.MealItemsCodec.decode(meal.itemsJson).foods.size
    return if (count > 0) "$count 项食物" else when (meal.mealType) {
        "早餐" -> "早餐记录"
        "午餐" -> "午餐记录"
        "晚餐" -> "晚餐记录"
        else -> "加餐记录"
    }
}
