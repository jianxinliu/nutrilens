package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.DestructiveConfirmDialog
import com.nutrilens.app.ui.components.DietDimensionRow
import com.nutrilens.app.ui.components.MealDetailDialog
import com.nutrilens.app.ui.components.DietStatusDot
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealWeekStats

/**
 * 近 7 天周视图：每天一行，看吃了什么（食物名 + 大致分类）与膳食结构，展开可看当天各维度与各餐。
 * 只做结构评估，不展示热量或营养。
 */
@Composable
fun MealWeekScreen(
    days: List<MealWeekStats.DayDetail>,
    onBack: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val recorded = days.filter { it.mealCount > 0 }
    var expanded by rememberSaveable { mutableStateOf<String?>(recorded.lastOrNull()?.dateKey) }
    // 整行可点，点了要真能看详情，不再是无反应的点击暗示
    var detailMeal by remember { mutableStateOf<MealEntity?>(null) }

    detailMeal?.let { meal ->
        MealDetailDialog(
            meal = meal,
            onEdit = { onEditMeal(meal) },
            onDismiss = { detailMeal = null }
        )
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "近 7 天", subtitle = "只看吃了什么", onBack = onBack)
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
                    else "共 ${recorded.sumOf { it.mealCount }} 餐 · 日常饮食一目了然",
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
                        expanded = expanded == day.dateKey,
                        onToggle = { expanded = if (expanded == day.dateKey) null else day.dateKey },
                        onOpenMeal = { detailMeal = it; onOpenMeal(it) },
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
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenMeal: (MealEntity) -> Unit,
    onEditMeal: (MealEntity) -> Unit,
    onDeleteMeal: (MealEntity) -> Unit
) {
    val hasMeals = day.mealCount > 0
    // 删除会连照片与点评一起清掉且不可恢复，先让用户确认再执行
    var pendingDelete by remember { mutableStateOf<MealEntity?>(null) }
    AppCard(contentPadding = Spacing.sm, onClick = if (hasMeals) onToggle else null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp)) {
                Text(day.label, style = MaterialTheme.typography.labelLarge)
                Text(if (hasMeals) "${day.mealCount} 餐" else "未记录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (hasMeals) day.foods.map { it.name }.distinct().take(8).joinToString("、")
                    else "没有记录",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2
                )
                if (hasMeals && day.categories.isNotEmpty()) {
                    Text(
                        day.categories.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasMeals) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        day.report.dimensions.forEach { d -> DietStatusDot(d.status) }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (day.report.hasWarn) "${day.report.warnCount} 项需注意" else "结构良好",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (expanded && hasMeals) {
            Spacer(Modifier.height(Spacing.xs))
            day.report.dimensions.forEach { DietDimensionRow(it, showAdvice = true) }
            if (day.report.special.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text("特别关注", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                day.report.special.forEach { DietDimensionRow(it, showAdvice = true) }
            }
            Spacer(Modifier.height(Spacing.xs))
            day.meals.forEach { meal ->
                val names = runCatching {
                    MealItemsCodec.decode(meal.itemsJson).foods.joinToString("、") { it.name }
                }.getOrDefault("")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMeal(meal) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(meal.mealType, style = MaterialTheme.typography.bodyMedium)
                        if (names.isNotBlank()) {
                            Text(names, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    IconButton(onClick = { onEditMeal(meal) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { pendingDelete = meal }) {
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
