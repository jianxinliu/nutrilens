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
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 首页：一个明确的主行动（拍照识别），加两个快捷入口与最近记录。
 * 目标是打开就能直接开始，其余功能一屏可达。
 */
@Composable
fun HomeScreen(
    history: List<HistoryEntity>,
    onScan: () -> Unit,
    onConsult: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdditives: () -> Unit,
    onOpenRecord: (HistoryEntity) -> Unit,
    mealsToday: List<MealEntity> = emptyList(),
    mealTarget: DailyNutritionTarget = DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0),
    onOpenMeal: () -> Unit = {}
) {
    val recent = history.take(3)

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
        ScanCta(onClick = onScan)

        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            QuickAction(
                title = "健康咨询",
                icon = Icons.Filled.Forum,
                onClick = onConsult,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                title = "添加剂百科",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = onOpenAdditives,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(Spacing.md))
        TodayMealCard(meals = mealsToday, target = mealTarget, onClick = onOpenMeal)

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
}

@Composable
private fun TodayMealCard(meals: List<MealEntity>, target: DailyNutritionTarget, onClick: () -> Unit) {
    val stats = remember(meals) { MealDayStats.compute(meals) }
    val kcal = meals.sumOf { it.kcalMid ?: 0.0 }
    val ratio = (kcal / target.kcal).coerceIn(0.0, 1.0).toFloat()
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("今日饮食", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Text("${(ratio * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
        Spacer(Modifier.height(Spacing.xs))
        if (meals.isEmpty()) {
            Text(
                "今天还没记录，拍一张记一餐",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${kcal.toInt()}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    " / ${target.kcal.toInt()} 千卡 · ${meals.size} 餐",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(Spacing.xs))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(Radius.pillShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(mealHint(stats, target), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun mealHint(stats: MealDayStats.Stats, target: DailyNutritionTarget): String = when {
    stats.sodiumMg > MealDayStats.SODIUM_LIMIT_MG -> "钠偏高，注意清淡些"
    stats.vegGrams < MealDayStats.VEGETABLE_GUIDELINE_G * 0.6 -> "蔬菜偏少，加点绿叶菜"
    stats.proteinG < target.proteinGrams * 0.6 -> "蛋白质偏少，补点蛋奶肉"
    else -> "搭配不错，继续保持"
}

@Composable
private fun ScanCta(onClick: () -> Unit) {
    val shape = Radius.xlShape
    val brush = Brush.linearGradient(
        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(shape)
            .background(brush)
            .clickable { onClick() }
            .padding(Spacing.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "拍照识别",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "营养成分表 · 配料表",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(Spacing.md))
            Row(
                Modifier
                    .clip(Radius.pillShape)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f))
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs + 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(Spacing.xs + 2.dp))
                Text("开始", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun QuickAction(title: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, onClick = onClick) {
        Box(
            Modifier
                .size(40.dp)
                .clip(Radius.smShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun RecentRow(item: HistoryEntity, onClick: () -> Unit) {
    val extra = MaterialTheme.extraColors
    val tone = severityTone(item.verdictLevel)
    val dotColor = when (tone) {
        StatusTone.SUCCESS -> extra.success
        StatusTone.WARNING -> extra.warning
        StatusTone.DANGER -> extra.danger
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(dotColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
        }
        Spacer(Modifier.width(Spacing.md))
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
