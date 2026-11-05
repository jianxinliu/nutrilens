package com.nutrilens.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.engine.DietDimension
import com.nutrilens.engine.DietStatus

/** 膳食维度状态对应的颜色：良好=主色，注意=错误色，留意=次要文字色。 */
@Composable
fun dietStatusColor(status: DietStatus): Color = when (status) {
    DietStatus.GOOD -> MaterialTheme.colorScheme.primary
    DietStatus.WARN -> MaterialTheme.colorScheme.error
    DietStatus.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
}

fun dietStatusLabel(status: DietStatus): String = when (status) {
    DietStatus.GOOD -> "良好"
    DietStatus.WARN -> "注意"
    DietStatus.INFO -> "留意"
}

@Composable
fun DietStatusDot(status: DietStatus, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(dietStatusColor(status))
    )
}

/**
 * 一条膳食维度：圆点状态 + 标题 + 状态词 + 依据；showAdvice 时追加指南建议。
 * 各页面共用，保证「依据」与「建议」两种信息的分层一致。
 */
@Composable
fun DietDimensionRow(
    dimension: DietDimension,
    showAdvice: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        DietStatusDot(dimension.status, Modifier.padding(top = 5.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    dimension.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    dietStatusLabel(dimension.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = dietStatusColor(dimension.status)
                )
            }
            Text(
                dimension.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showAdvice && dimension.advice.isNotBlank()) {
                Text(
                    "建议：${dimension.advice}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** 膳食餐盘各分类的固定配色，保证图例与扇区一致、跨页面稳定。 */
fun dietCategoryColor(category: String): Color = when (category) {
    MealCategories.STAPLE -> Color(0xFFE0A93B)
    MealCategories.PROTEIN -> Color(0xFFD96459)
    MealCategories.VEGETABLE -> Color(0xFF7FA650)
    MealCategories.FRUIT -> Color(0xFFE88A54)
    MealCategories.DAIRY_DRINK -> Color(0xFF6FA8DC)
    MealCategories.SNACK -> Color(0xFFB084CC)
    else -> Color(0xFF9AA0A6)
}

/**
 * 膳食餐盘环形图：按「食物种类数」划分各分类扇区，一眼看出主食/蔬菜/蛋白的结构比例。
 * 圆环只表示种类构成，不代表份量或热量；中心显示今天记录的食物种类总数。
 */
@Composable
fun DietPlateChart(
    counts: List<Pair<String, Int>>,
    totalKinds: Int,
    modifier: Modifier = Modifier,
    ringSize: androidx.compose.ui.unit.Dp = 116.dp
) {
    val total = counts.sumOf { it.second }.coerceAtLeast(1)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = 22.dp.toPx()
                val gap = if (counts.size > 1) 3f else 0f
                var start = -90f
                counts.forEach { (category, n) ->
                    val sweep = 360f * n / total
                    drawArc(
                        color = dietCategoryColor(category),
                        startAngle = start + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(1.5f),
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$totalKinds",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("种食物", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            counts.forEach { (category, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(dietCategoryColor(category)))
                    Spacer(Modifier.width(6.dp))
                    Text(category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Text("$n 项", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
