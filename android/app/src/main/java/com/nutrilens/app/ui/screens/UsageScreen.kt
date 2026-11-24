package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.AiPurpose
import com.nutrilens.app.data.AiUsageEntity
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.BrandGreen600
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.AiPricing
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class Period(val label: String) { TODAY("今天"), WEEK("近 7 天"), MONTH("本月"), ALL("全部") }

/** 一组记录的汇总。 */
private data class Totals(
    val calls: Int = 0,
    val failed: Int = 0,
    val requests: Int = 0,
    val prompt: Long = 0,
    val hit: Long = 0,
    val completion: Long = 0,
    val reasoning: Long = 0,
    val search: Int = 0,
    val fetch: Int = 0,
    val cost: Double = 0.0,
    val unpriced: Int = 0
) {
    val tokens get() = prompt + completion
    val hitRate get() = if (prompt > 0) hit * 100.0 / prompt else 0.0
}

private fun List<AiUsageEntity>.totals(): Totals = fold(Totals()) { t, e ->
    t.copy(
        calls = t.calls + 1,
        failed = t.failed + if (e.ok) 0 else 1,
        requests = t.requests + e.requests,
        prompt = t.prompt + e.promptTokens,
        hit = t.hit + e.cacheHitTokens,
        completion = t.completion + e.completionTokens,
        reasoning = t.reasoning + e.reasoningTokens,
        search = t.search + e.searchCalls,
        fetch = t.fetch + e.fetchCalls,
        cost = t.cost + (e.costYuan ?: 0.0),
        unpriced = t.unpriced + if (e.costYuan == null && e.totalTokens > 0) 1 else 0
    )
}

private fun startOf(p: Period, now: Long): Long {
    if (p == Period.ALL) return 0
    val c = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    when (p) {
        Period.WEEK -> c.add(Calendar.DAY_OF_MONTH, -6)
        Period.MONTH -> c.set(Calendar.DAY_OF_MONTH, 1)
        else -> {}
    }
    return c.timeInMillis
}

fun formatYuan(v: Double): String = when {
    v == 0.0 -> "¥0"
    v < 0.01 -> "¥" + "%.4f".format(v)
    v < 1 -> "¥" + "%.3f".format(v)
    else -> "¥" + "%.2f".format(v)
}

fun formatTokens(n: Long): String = when {
    n >= 1_000_000 -> "%.2fM".format(n / 1_000_000.0)
    n >= 10_000 -> "%.1fk".format(n / 1000.0)
    n >= 1_000 -> "%.2fk".format(n / 1000.0)
    else -> n.toString()
}

private data class DaySummary(
    val date: String,
    val cost: Double,
    val calls: Int,
    val failed: Int,
    val tokens: Long,
    val search: Int,
    val unpriced: Int
)

/** 按天汇（旧在前）。 */
private fun dailySummaries(records: List<AiUsageEntity>, now: Long, n: Int): List<DaySummary> {
    val fmt = SimpleDateFormat("M/d (E)", Locale.getDefault())
    val start = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, -(n - 1))
    }
    return (0 until n).map { i ->
        val dayStart = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
        val dayEnd = (dayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val total = records.filter { it.createdAt >= dayStart.timeInMillis && it.createdAt < dayEnd.timeInMillis }.totals()
        DaySummary(
            date = fmt.format(dayStart.time),
            cost = total.cost,
            calls = total.calls,
            failed = total.failed,
            tokens = total.tokens,
            search = total.search + total.fetch,
            unpriced = total.unpriced
        )
    }
}

@Composable
fun UsageScreen(
    records: List<AiUsageEntity>,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var showConfirm by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val from = startOf(period, now)
    val inPeriod = records.filter { it.createdAt >= from }
    val totals = inPeriod.totals()
    val byPurpose = inPeriod.groupBy { it.purpose }.mapValues { it.value.totals() }.entries.sortedByDescending { it.value.cost }
    val daily = dailySummaries(records, now, 14)

    Column(Modifier.fillMaxSize()) {
        AppTopBar(
            title = "AI 费用与用量",
            onBack = onBack,
            actions = {
                if (records.isNotEmpty()) TextButton(onClick = { showConfirm = true }) { Text("清空") }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screenH, end = Spacing.screenH, top = Spacing.sm, bottom = Spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            item {
                SegmentedControl(
                    options = Period.entries.map { it.label },
                    selectedIndex = Period.entries.indexOf(period),
                    onSelect = { period = Period.entries[it] }
                )
            }
            item { SummaryHero(totals) }
            if (records.isNotEmpty()) item { DailyChart(daily.map { it.date to it.cost }) }
            if (byPurpose.isNotEmpty()) item {
                SectionHeader("按用途")
                AppCard {
                    byPurpose.forEachIndexed { i, (purpose, t) ->
                        if (i > 0) Spacer(Modifier.height(Spacing.sm))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(AiPurpose.label(purpose), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    "${t.calls} 次 · ${formatTokens(t.tokens)} tokens" +
                                        (if (t.search + t.fetch > 0) " · 检索 ${t.search + t.fetch} 次" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(formatYuan(t.cost), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (inPeriod.isEmpty()) {
                item {
                    AppCard {
                        Text(
                            if (records.isEmpty()) "还没有 AI 调用记录。用 AI 识别标签或生成解读后，这里会记录每次的 token 和费用。"
                            else "这个时间段没有记录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item { SectionHeader(title = "按天汇总", subtitle = "${daily.size} 天") }
                items(daily, key = { it.date }) { ds -> DayRow(ds) }
            }
            item {
                Text(
                    "费用为估算：按 ${AiPricing.PRICE_SOURCE}，区分缓存命中 / 未命中和高峰 / 空闲时段" +
                        "（高峰为北京时间工作日 9–12 点、14–18 点，法定节假日按工作日估算），联网检索每次 ¥0.005。" +
                        "其他服务商没有内置价格，只记录 token。实际扣费以服务商账单为准。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("清空用量记录？") },
            text = { Text("只删除本机的统计记录，不影响服务商账单。") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; onClear() }) {
                    Text("清空", color = MaterialTheme.extraColors.danger)
                }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun SummaryHero(t: Totals) {
    val isDark = MaterialTheme.extraColors.isDark
    val gradient = if (isDark) {
        listOf(androidx.compose.ui.graphics.Color(0xFF1E4935), androidx.compose.ui.graphics.Color(0xFF2D654A))
    } else {
        listOf(BrandGreen700, BrandGreen600)
    }
    val onHero = androidx.compose.ui.graphics.Color(0xFFFFFBF7)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(Radius.xlShape)
            .background(Brush.linearGradient(gradient))
            .padding(Spacing.xl)
    ) {
        Column {
            Text("估算费用", color = onHero.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            Text(formatYuan(t.cost), color = onHero, style = MaterialTheme.typography.displaySmall)
            if (t.unpriced > 0) {
                Text("另有 ${t.unpriced} 次调用的服务商无内置价格，未计入", color = onHero.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth()) {
                HeroMetric("调用", "${t.calls} 次" + if (t.failed > 0) "（失败 ${t.failed}）" else "", Modifier.weight(1f), onHero)
                HeroMetric("Tokens", formatTokens(t.tokens), Modifier.weight(1f), onHero)
                HeroMetric("缓存命中", if (t.prompt > 0) "%.0f%%".format(t.hitRate) else "—", Modifier.weight(1f), onHero)
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth()) {
                HeroMetric("输入", formatTokens(t.prompt), Modifier.weight(1f), onHero)
                HeroMetric("输出（含思考）", formatTokens(t.completion), Modifier.weight(1f), onHero)
                HeroMetric("联网检索", "${t.search + t.fetch} 次", Modifier.weight(1f), onHero)
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, modifier: Modifier, onHero: androidx.compose.ui.graphics.Color) {
    Column(modifier) {
        Text(label, color = onHero.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
        Text(value, color = onHero, style = MaterialTheme.typography.titleMedium)
    }
}

/** 最近 n 天每天的费用，旧的在前。 */
private fun dailyCost(records: List<AiUsageEntity>, now: Long, n: Int): List<Pair<String, Double>> {
    val fmt = SimpleDateFormat("M/d", Locale.getDefault())
    val start = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, -(n - 1))
    }
    return (0 until n).map { i ->
        val dayStart = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
        val dayEnd = (dayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val cost = records.filter { it.createdAt >= dayStart.timeInMillis && it.createdAt < dayEnd.timeInMillis }
            .sumOf { it.costYuan ?: 0.0 }
        fmt.format(dayStart.time) to cost
    }
}

@Composable
private fun DailyChart(days: List<Pair<String, Double>>) {
    val max = days.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    SectionHeader("近 14 天费用")
    AppCard {
        // 柱形本身读屏读不出，补一句汇总
        Row(
            Modifier
                .fillMaxWidth()
                .height(110.dp)
                .semantics {
                    contentDescription = "近 14 天费用，最高 ${formatYuan(days.maxOf { it.second })}，" +
                        "最近一天 ${formatYuan(days.last().second)}"
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            days.forEach { (_, v) ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    val frac = (v / max).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(if (v > 0) frac.coerceAtLeast(0.03f) else 0.01f)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (v > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(days.first().first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("最高 ${formatYuan(days.maxOf { it.second })}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(days.last().first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayRow(ds: DaySummary) {
    val failedNote = if (ds.failed > 0) " 失败 ${ds.failed}" else ""
    val unpricedNote = if (ds.unpriced > 0) " · 无价格 ${ds.unpriced} 次" else ""
    AppCard(contentPadding = Spacing.md) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ds.date, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    "${ds.calls} 次 · ${formatTokens(ds.tokens)} tokens${failedNote}" +
                        if (ds.search > 0) " · 检索 ${ds.search} 次" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(formatYuan(ds.cost), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
