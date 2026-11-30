package com.nutrilens.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import com.nutrilens.app.ui.theme.BrandGreen600
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.Ink400
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.SciBlue500
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta300
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietDimension
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.FoodNutrition
import kotlin.math.roundToInt

/** 膳食维度状态对应的颜色：良好=鼠尾草绿，注意=陶土告警色，留意=暖石色。 */
@Composable
fun dietStatusColor(status: DietStatus): Color = when (status) {
    DietStatus.GOOD -> MaterialTheme.colorScheme.primary
    DietStatus.WARN -> MaterialTheme.extraColors.warmAccent
    DietStatus.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun dietStatusBg(status: DietStatus): Color = when (status) {
    DietStatus.GOOD -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    DietStatus.WARN -> MaterialTheme.extraColors.warmContainer.copy(alpha = 0.85f)
    DietStatus.INFO -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun dietStatusOnContainer(status: DietStatus): Color {
    val extra = MaterialTheme.extraColors
    return when (status) {
        DietStatus.GOOD -> extra.onSuccessContainer
        DietStatus.WARN -> extra.onDangerContainer
        DietStatus.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

fun dietStatusLabel(status: DietStatus): String = when (status) {
    DietStatus.GOOD -> "良好"
    DietStatus.WARN -> "需补"
    DietStatus.INFO -> "留意"
}

/** 维度短标签：色点旁展示用，避免写满完整标题。 */
fun dietDimensionShortLabel(id: String): String = when (id) {
    DietQuality.ID_DIVERSITY -> "多样"
    DietQuality.ID_VEG_FRUIT -> "蔬果"
    DietQuality.ID_DAIRY_SOY_NUTS -> "奶豆"
    DietQuality.ID_WHOLE_GRAIN -> "全谷"
    DietQuality.ID_PROTEIN -> "蛋白"
    DietQuality.ID_OIL_SALT -> "油盐"
    DietQuality.ID_SUGAR -> "控糖"
    DietQuality.ID_GLYCEMIC -> "升糖"
    DietQuality.ID_REGULARITY -> "规律"
    DietQuality.ID_WATER -> "饮水"
    else -> id.take(2)
}

@Composable
fun DietStatusDot(status: DietStatus, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(dietStatusColor(status))
    )
}

/** 柔和胶囊色点 + 极短标签，告别冰冷报错感。 */
@Composable
fun DietDimensionChip(dimension: DietDimension, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(dietStatusBg(dimension.status))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        DietStatusDot(dimension.status)
        Text(
            dietDimensionShortLabel(dimension.id),
            style = MaterialTheme.typography.labelMedium,
            color = dietStatusOnContainer(dimension.status),
            fontWeight = if (dimension.status == DietStatus.WARN) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

/** 一排维度柔和胶囊。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DietDimensionLegend(
    dimensions: List<DietDimension>,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        dimensions.forEach { DietDimensionChip(it) }
    }
}

/**
 * 缺失项温和提示行：标题用暖陶土强调，下方给一句可执行补法。
 */
@Composable
fun DietGapRow(
    dimension: DietDimension,
    tip: String? = null,
    modifier: Modifier = Modifier
) {
    val body = tip?.takeIf { it.isNotBlank() }
        ?: dimension.advice.takeIf { it.isNotBlank() }
        ?: dimension.detail
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.extraColors.warmAccent)
        )
        Column(Modifier.weight(1f)) {
            Text(
                dimension.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (body.isNotBlank()) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 一条膳食维度：圆点状态 + 标题 + 状态词 + 依据；showAdvice 时追加指南建议。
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
        DietStatusDot(dimension.status, Modifier.padding(top = 6.dp))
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

/**
 * 今日热量与三大宏量营养概览条。
 */
@Composable
fun DailyNutritionDashboard(
    consumed: FoodNutrition,
    kcalMin: Double,
    kcalMax: Double,
    target: DailyNutritionTarget?,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${consumed.kcal.roundToInt()}",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (target != null) "/ ${target.kcal.roundToInt()} kcal" else "kcal（估算）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (target != null) {
                val remain = (target.kcal - consumed.kcal).roundToInt()
                Text(
                    if (remain >= 0) "余约 $remain kcal" else "超出约 ${-remain} kcal",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (remain >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.extraColors.warmAccent,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            } else if (kcalMin > 0 && kcalMax > kcalMin) {
                Text(
                    "区间 ${kcalMin.roundToInt()}–${kcalMax.roundToInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        if (target != null && target.kcal > 0) {
            Spacer(Modifier.height(Spacing.xs))
            val ratio = (consumed.kcal / target.kcal).toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(Radius.pill)),
                color = if (consumed.kcal <= target.kcal * 1.1) MaterialTheme.colorScheme.primary else MaterialTheme.extraColors.warmAccent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            MacroBarTile(
                label = "蛋白质",
                grams = consumed.protein,
                targetGrams = target?.proteinGrams,
                barColor = Color.White.copy(alpha = 0.72f),
                bgColor = BrandGreen700,
                textColor = Color.White,
                modifier = Modifier.weight(1f)
            )
            MacroBarTile(
                label = "碳水",
                grams = consumed.carbs,
                targetGrams = target?.carbsGrams,
                barColor = Color.White.copy(alpha = 0.72f),
                bgColor = Terracotta700,
                textColor = Color.White,
                modifier = Modifier.weight(1f)
            )
            MacroBarTile(
                label = "脂肪",
                grams = consumed.fat,
                targetGrams = target?.fatGrams,
                barColor = Color.White.copy(alpha = 0.72f),
                bgColor = SciBlue500,
                textColor = Color.White,
                modifier = Modifier.weight(1f)
            )
        }
        // 纤维不做成第四块色块（会把一行挤坏），只用一行小字补足「达标没有」。
        // 个人目标还没算出来时按膳食指南的每日 25 g 兜底，避免这一行时有时无。
        run {
            Spacer(Modifier.height(Spacing.sm))
            val fiberTarget = target?.fiberGrams?.takeIf { it > 0 } ?: 25.0
            val fiber = consumed.fiber
            val fiberOk = fiber >= fiberTarget * 0.8
            Text(
                "纤维 ${fiber.roundToInt()} / ${fiberTarget.roundToInt()} g" + if (fiberOk) " · 够了" else " · 还差 ${(fiberTarget - fiber).coerceAtLeast(0.0).roundToInt()} g",
                style = MaterialTheme.typography.labelMedium,
                color = if (fiberOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.extraColors.warmAccent
            )
        }
    }
}

@Composable
private fun MacroBarTile(
    label: String,
    grams: Double,
    targetGrams: Double?,
    barColor: Color,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.md))
            .background(bgColor)
            .padding(horizontal = Spacing.sm, vertical = Spacing.sm)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = textColor)
        Spacer(Modifier.height(2.dp))
        Text(
            if (targetGrams != null && targetGrams > 0) "${grams.roundToInt()}/${targetGrams.roundToInt()}g"
            else "${grams.roundToInt()} g",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
        if (targetGrams != null && targetGrams > 0) {
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (grams / targetGrams).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(Radius.pill)),
                color = barColor,
                trackColor = Color.White.copy(alpha = 0.28f)
            )
        }
    }
}

/** 膳食餐盘各分类的温暖自然配色（低饱和、杂志感）。 */
fun dietCategoryColor(category: String): Color = when (category) {
    MealCategories.STAPLE -> Color(0xFFD4922A)
    MealCategories.PROTEIN -> Terracotta700
    MealCategories.VEGETABLE -> BrandGreen600
    MealCategories.FRUIT -> Terracotta500
    MealCategories.DAIRY -> SciBlue500
    MealCategories.SNACK -> Terracotta300
    else -> Ink400
}

/**
 * 膳食餐盘环形图：按「食物种类数」划分各分类扇区，一眼看出主食/蔬菜/蛋白的结构比例。
 */
@Composable
fun DietPlateChart(
    counts: List<Pair<String, Int>>,
    totalKinds: Int,
    modifier: Modifier = Modifier,
    ringSize: androidx.compose.ui.unit.Dp = 112.dp
) {
    val total = counts.sumOf { it.second }.coerceAtLeast(1)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = 18.dp.toPx()
                val gap = if (counts.size > 1) 10f else 0f
                var start = -90f
                counts.forEach { (category, n) ->
                    val sweep = 360f * n / total
                    val drawable = (sweep - gap).coerceAtLeast(3f)
                    drawArc(
                        color = dietCategoryColor(category),
                        startAngle = start + gap / 2f,
                        sweepAngle = drawable,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$totalKinds",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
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
