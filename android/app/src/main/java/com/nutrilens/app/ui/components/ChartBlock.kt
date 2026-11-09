package com.nutrilens.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.MiniJson
import com.nutrilens.app.ui.theme.Spacing

/**
 * 咨询回答里的简单图表。
 *
 * 模型只输出一段 JSON（见 AgentPrompt 的「简单图表」），这里负责解析并用 Compose 画出来：
 * bars=柱状、progress=进度条、donut=占比环。只用本机数据，不联网、不引入绘图库。
 * 解析失败时整段不渲染，避免把坏 JSON 当正文显示。
 */

internal data class ChartPoint(
    val label: String,
    val value: Double,
    val target: Double?,
    val colorKey: String
)

internal data class ChartSpec(
    val kind: String,
    val title: String?,
    val unit: String,
    val points: List<ChartPoint>
)

internal object ChartSpecParser {

    private val KINDS = setOf("bars", "progress", "donut", "line", "stacked")

    private fun normalizeKind(raw: String): String? = when (raw.trim().lowercase()) {
        "bars", "bar", "column", "columns", "柱状", "柱状图" -> "bars"
        "progress", "进度", "进度条" -> "progress"
        "donut", "pie", "ring", "占比", "环形", "饼图" -> "donut"
        "line", "trend", "折线", "趋势", "趋势图" -> "line"
        "stacked", "stack", "stackedbar", "堆叠", "堆叠条", "构成" -> "stacked"
        else -> null
    }

    private fun toDouble(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    fun parse(json: String): ChartSpec? {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        val kind = (root["kind"] as? String)?.let(::normalizeKind) ?: return null
        val rawData = root["data"] as? List<*> ?: return null
        val points = rawData.mapNotNull { raw ->
            val item = raw as? Map<*, *> ?: return@mapNotNull null
            val label = (item["label"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val value = toDouble(item["value"]) ?: return@mapNotNull null
            if (!value.isFinite()) return@mapNotNull null
            val target = toDouble(item["target"])?.takeIf { it.isFinite() }
            val colorKey = (item["color"] as? String).orEmpty().trim().lowercase()
            ChartPoint(label, value, target, colorKey)
        }
        if (points.isEmpty()) return null
        return ChartSpec(
            kind = kind,
            title = (root["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
            unit = (root["unit"] as? String)?.trim().orEmpty(),
            points = points
        )
    }
}

@Composable
fun ChartBlock(json: String, modifier: Modifier = Modifier) {
    val spec = remember(json) {
        ChartSpecParser.parse(json)
    } ?: run {
        Text(
            "（图表暂时无法显示）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    AppCard(modifier = modifier.fillMaxWidth(), contentPadding = Spacing.md) {
        spec.title?.let {
            Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(Spacing.sm))
        }
        when (spec.kind) {
            "bars" -> BarsChart(spec)
            "progress" -> ProgressChart(spec)
            "line" -> LineChart(spec)
            "stacked" -> StackedChart(spec)
            else -> DonutChart(spec)
        }
    }
}

@Composable
private fun BarsChart(spec: ChartSpec) {
    val max = spec.points.maxOf { it.value }.coerceAtLeast(0.0001)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Bottom
    ) {
        spec.points.forEach { point ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmt(point.value), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.xxs))
                Box(Modifier.height(72.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .width(24.dp)
                            .height((point.value / max * 72).toInt().coerceAtLeast(3).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pointColor(point.colorKey, 0))
                    )
                }
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    point.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
    if (spec.unit.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.xs))
        Text("单位：${spec.unit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProgressChart(spec: ChartSpec) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        spec.points.forEachIndexed { index, point ->
            val target = point.target?.takeIf { it > 0 }
            val ratio = if (target != null) (point.value / target).toFloat() else (point.value / 100.0).toFloat()
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(point.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        if (target != null) "${fmt(point.value)}/${fmt(target)}${spec.unit}" else "${fmt(point.value)}${spec.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(Spacing.xxs))
                LinearProgressIndicator(
                    progress = { ratio.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = pointColor(point.colorKey, index),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }
    }
}

@Composable
private fun DonutChart(spec: ChartSpec) {
    val total = spec.points.sumOf { it.value }.takeIf { it > 0 } ?: return
    // 颜色在 Composable 上下文先算好，Canvas 的 DrawScope 里不能调用 @Composable
    val colors = spec.points.mapIndexed { index, point -> pointColor(point.colorKey, index) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(96.dp)) {
            var start = -90f
            spec.points.forEachIndexed { index, point ->
                val sweep = (point.value / total).toFloat() * 360f
                drawArc(
                    color = colors[index],
                    startAngle = start,
                    sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                    useCenter = false,
                    style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
                )
                start += sweep
            }
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            spec.points.forEachIndexed { index, point ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors[index]))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        point.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${fmt(point.value)}${spec.unit} · ${(point.value / total * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}


@Composable
private fun LineChart(spec: ChartSpec) {
    val values = spec.points.map { it.value }
    val minV = values.min()
    val maxV = values.max()
    val span = (maxV - minV).takeIf { it > 0 } ?: 1.0
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.surfaceContainerHigh
    // 折线本身读屏读不出，给一串可朗读的数据点作文字替代
    val chartSummary = spec.points.joinToString("，") { "${it.label} ${fmt(it.value)}${spec.unit}" }
    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .semantics { contentDescription = (spec.title?.let { "$it：" } ?: "") + chartSummary }
        ) {
            val pad = 10.dp.toPx()
            drawLine(gridColor, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), strokeWidth = 1.dp.toPx())
            val n = values.size
            val stepX = if (n > 1) (size.width - 2 * pad) / (n - 1) else 0f
            val points = values.mapIndexed { i, v ->
                Offset(
                    pad + stepX * i,
                    pad + (size.height - 2 * pad) * (1 - ((v - minV) / span)).toFloat()
                )
            }
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            points.forEach { drawCircle(lineColor, radius = 3.dp.toPx(), center = it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            spec.points.forEach {
                Text(it.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (spec.unit.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text("单位：${spec.unit}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StackedChart(spec: ChartSpec) {
    val total = spec.points.sumOf { it.value }.takeIf { it > 0 } ?: return
    val colors = spec.points.mapIndexed { index, point -> pointColor(point.colorKey, index) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(6.dp))
        ) {
            spec.points.forEachIndexed { index, point ->
                Box(
                    Modifier
                        .weight((point.value / total).toFloat().coerceAtLeast(0.001f))
                        .fillMaxHeight()
                        .background(colors[index])
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            spec.points.forEachIndexed { index, point ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors[index]))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(point.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Text(
                        "${fmt(point.value)}${spec.unit} · ${(point.value / total * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun pointColor(key: String, index: Int): Color {
    val scheme = MaterialTheme.colorScheme
    return when (key) {
        "primary" -> scheme.primary
        "secondary" -> scheme.secondary
        "tertiary" -> scheme.tertiary
        "error" -> scheme.error
        else -> when (index % 4) {
            0 -> scheme.primary
            1 -> scheme.tertiary
            2 -> scheme.secondary
            else -> scheme.error
        }
    }
}

private fun fmt(value: Double): String =
    if (value >= 100 || value == value.toLong().toDouble()) value.toLong().toString()
    else "%.1f".format(value)
