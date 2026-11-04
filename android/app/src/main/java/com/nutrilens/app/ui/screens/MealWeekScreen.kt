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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealWeekStats
import com.nutrilens.engine.DailyNutritionTarget

/**
 * 近 7 天周视图：每天一行，展开可看当天各餐，点某一餐进详情。
 * 统计全在本地算，不联网。
 */
@Composable
fun MealWeekScreen(
    days: List<MealWeekStats.DayDetail>,
    target: DailyNutritionTarget,
    targetIsPersonalized: Boolean,
    onBack: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val recorded = days.filter { it.meals.isNotEmpty() }
    val totalKcal = recorded.sumOf { it.kcal }
    val maxKcal = maxOf(recorded.maxOfOrNull { it.kcal } ?: 0.0, target.kcal)
    var expanded by remember { mutableStateOf<String?>(recorded.lastOrNull { it.dateKey == days.last().dateKey }?.dateKey) }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "近 7 天", subtitle = "本地统计，供参考", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
        ) {
            AppCard {
                Text("记录 ${recorded.size} 天", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    if (recorded.isEmpty()) "这 7 天还没有记录"
                    else "共 ${totalKcal.toInt()} 千卡 · 日均 ${(totalKcal / recorded.size).toInt()} 千卡" +
                        if (targetIsPersonalized) " · 目标 ${target.kcal.toInt()} 千卡/天" else " · 通用成人参考 ${target.kcal.toInt()} 千卡/天",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(Spacing.lg))

            if (recorded.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Edit,
                    title = "还没有可看的记录",
                    subtitle = "在「饮食」页记录几餐后，这里会按天汇总。"
                )
            } else {
                SectionHeader(title = "每天", subtitle = "点一天展开当天餐食")
                Spacer(Modifier.height(Spacing.sm))
                days.forEach { day ->
                    DayRow(
                        day = day,
                        maxKcal = maxKcal,
                        expanded = expanded == day.dateKey,
                        onToggle = { expanded = if (expanded == day.dateKey) null else day.dateKey },
                        onOpenMeal = onOpenMeal,
                        onEditMeal = onEditMeal,
                        onDeleteMeal = onDeleteMeal
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
            Spacer(Modifier.height(Spacing.xxxl))
        }
    }
}

@Composable
private fun DayRow(
    day: MealWeekStats.DayDetail,
    maxKcal: Double,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val hasMeals = day.meals.isNotEmpty()
    AppCard(contentPadding = Spacing.sm, onClick = if (hasMeals) onToggle else null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp)) {
                Text(day.label, style = MaterialTheme.typography.labelLarge)
                Text(if (hasMeals) "${day.meals.size} 餐" else "未记录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                val ratio = if (maxKcal > 0) (day.kcal / maxKcal).toFloat().coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(ratio)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (hasMeals) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    if (hasMeals) "${day.kcal.toInt()} 千卡 · 蛋白 ${day.proteinG.toInt()}g · 钠 ${day.sodiumMg.toInt()}mg"
                    else "没有记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (expanded && hasMeals) {
            Spacer(Modifier.height(Spacing.xs))
            day.meals.forEach { meal ->
                val names = runCatching {
                    MealItemsCodec.decode(meal.itemsJson).foods.joinToString("、") { it.food.name }
                }.getOrDefault("")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMeal(meal) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${meal.mealType} · ${meal.kcalMid?.toInt() ?: 0} 千卡",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (names.isNotBlank()) {
                            Text(names, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { onEditMeal(meal) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDeleteMeal(meal) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
