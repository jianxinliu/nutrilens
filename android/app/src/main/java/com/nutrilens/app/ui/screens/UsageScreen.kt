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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.AiPurpose
import com.nutrilens.app.data.AiUsageEntity
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal500
import com.nutrilens.app.ui.theme.Teal700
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
    val daily = dailyCost(records, now, 14)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
            Text("AI 费用与用量", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (records.isNotEmpty()) TextButton(onClick = { showConfirm = true }) { Text("清空") }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Period.entries.forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label, fontSize = 12.sp) })
                    }
                }
            }
            item { SummaryCard(totals) }
            if (records.isNotEmpty()) item { DailyChart(daily) }
            if (byPurpose.isNotEmpty()) item {
                UsageCard("按用途") {
                    byPurpose.forEach { (purpose, t) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(AiPurpose.label(purpose), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "${t.calls} 次 · ${formatTokens(t.tokens)} tokens" +
                                        (if (t.search + t.fetch > 0) " · 检索 ${t.search + t.fetch} 次" else ""),
                                    fontSize = 11.sp, color = Muted
                                )
                            }
                            Text(formatYuan(t.cost), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
            if (inPeriod.isEmpty()) item {
                Text(
                    if (records.isEmpty()) "还没有 AI 调用记录。用 AI 识别标签或生成解读后，这里会记录每次的 token 和费用。" else "这个时间段没有记录。",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                item { Text("调用明细（${inPeriod.size}）", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                items(inPeriod.take(200), key = { it.id }) { RecordRow(it) }
            }
            item {
                Text(
                    "费用为估算：按 ${AiPricing.PRICE_SOURCE}，区分缓存命中 / 未命中和高峰 / 空闲时段" +
                        "（高峰为北京时间工作日 9–12 点、14–18 点，法定节假日按工作日估算），联网检索每次 ¥0.005。" +
                        "其他服务商没有内置价格，只记录 token。实际扣费以服务商账单为准。",
                    fontSize = 11.sp, color = Muted
                )
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("清空用量记录？") },
            text = { Text("只删除本机的统计记录，不影响服务商账单。") },
            confirmButton = { TextButton(onClick = { showConfirm = false; onClear() }) { Text("清空", color = Bad) } },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun UsageCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SummaryCard(t: Totals) {
    Card(colors = CardDefaults.cardColors(containerColor = Teal700), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("估算费用", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Text(formatYuan(t.cost), color = androidx.compose.ui.graphics.Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (t.unpriced > 0) {
                Text("另有 ${t.unpriced} 次调用的服务商没有内置价格，未计入", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("调用", "${t.calls} 次" + if (t.failed > 0) "（失败 ${t.failed}）" else "", Modifier.weight(1f))
                Metric("Tokens", formatTokens(t.tokens), Modifier.weight(1f))
                Metric("缓存命中", if (t.prompt > 0) "%.0f%%".format(t.hitRate) else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("输入", formatTokens(t.prompt), Modifier.weight(1f))
                Metric("输出（含思考）", formatTokens(t.completion), Modifier.weight(1f))
                Metric("联网检索", "${t.search + t.fetch} 次", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
        Text(value, color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
    UsageCard("近 14 天费用") {
        Row(
            Modifier.fillMaxWidth().height(110.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            days.forEach { (_, v) ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    val frac = (v / max).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(if (v > 0) frac.coerceAtLeast(0.03f) else 0.01f)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (v > 0) Teal500 else CardBorder)
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(days.first().first, fontSize = 10.sp, color = Muted)
            Text("最高 ${formatYuan(days.maxOf { it.second })}", fontSize = 10.sp, color = Muted)
            Text(days.last().first, fontSize = 10.sp, color = Muted)
        }
    }
}

@Composable
private fun RecordRow(e: AiUsageEntity) {
    val time = remember(e.createdAt) { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(e.createdAt)) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(AiPurpose.label(e.purpose), fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(e.costYuan?.let { formatYuan(it) } ?: "—", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(
                "$time · ${e.model} · ${"%.1f".format(e.elapsedMs / 1000.0)} 秒" + if (e.requests > 1) " · ${e.requests} 轮" else "",
                fontSize = 11.sp, color = Muted
            )
            Spacer(Modifier.width(2.dp))
            Text(
                buildString {
                    append("输入 ${formatTokens(e.promptTokens)}")
                    if (e.cacheHitTokens > 0) append("（命中 ${formatTokens(e.cacheHitTokens)}）")
                    append(" · 输出 ${formatTokens(e.completionTokens)}")
                    if (e.reasoningTokens > 0) append("（思考 ${formatTokens(e.reasoningTokens)}）")
                    if (e.searchCalls + e.fetchCalls > 0) append(" · 检索 ${e.searchCalls + e.fetchCalls} 次")
                },
                fontSize = 11.sp, color = Muted
            )
            if (!e.ok) Text("未完成：${e.note.ifBlank { "请求失败" }}", fontSize = 11.sp, color = Bad)
        }
    }
}
