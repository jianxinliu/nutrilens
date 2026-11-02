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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.severityColor
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700
import com.nutrilens.engine.Advisory
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.DailyLimitItem
import com.nutrilens.engine.NutrientRow
import com.nutrilens.engine.RatioCheck

@Composable
fun ResultScreen(
    result: AnalysisResult?,
    imagePath: String? = null,
    productTitle: String? = null,
    source: com.nutrilens.app.vm.RecognitionSource? = null,
    memoryAlerts: List<com.nutrilens.app.vm.MemoryAlert> = emptyList(),
    onBack: () -> Unit,
    aiConfigured: Boolean,
    onOpenAi: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                productTitle?.takeIf { it.isNotBlank() }?.take(24) ?: "分析结果",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (result == null || !result.ok) {
            EmptyResult()
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (imagePath != null) item { ScanImagePreview(imagePath) }
            source?.let { src -> item { com.nutrilens.app.ui.SourceNote(src) } }

            item { VerdictCard(result) }

            if (memoryAlerts.isNotEmpty()) item { com.nutrilens.app.ui.MemoryAlertCard(memoryAlerts) }

            item { AiEntryCard(configured = aiConfigured, onOpen = onOpenAi, onOpenSettings = onOpenSettings) }

            if (result.parseWarnings.isNotEmpty()) {
                item { ParseWarningsCard(result.parseWarnings) }
            }

            if (result.ratioChecks.isNotEmpty()) {
                item { SectionCard("供能比分析") { EnergyBlock(result.ratioChecks) } }
            }

            if (result.warnings.isNotEmpty()) {
                item { SectionCard("风险提示") { WarningsBlock(result.warnings) } }
            }

            item { SectionCard("每日建议上限") { DailyLimitBlock(result) } }

            item { SectionCard("营养成分（每100g）") { NutrientTable(result.nutrientRows) } }

            item { SectionCard("给您的建议") { SuggestionsBlock(result.suggestions) }
            }
        }
    }
}

@Composable
private fun VerdictCard(result: AnalysisResult) {
    val c = severityColor(result.verdict.level)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = c.copy(alpha = 0.12f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(56.dp).clip(CircleShape).background(c),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (result.verdict.level) {
                        "good" -> "优"; "warn" -> "中"; "bad" -> "差"; else -> "?"
                    },
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp
                )
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(result.verdict.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = c)
                Spacer(Modifier.height(2.dp))
                Text(result.verdict.summary, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "基准：${result.basisLabel}",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun AiEntryCard(configured: Boolean, onOpen: () -> Unit, onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Teal700.copy(alpha = 0.08f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("AI 健康解读", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Teal700)
            Spacer(Modifier.height(6.dp))
            Text(
                if (configured)
                    "让 AI 结合本地分析结果与权威膳食指南，解释这款食品的营养特点、食用量建议和注意事项。会发送营养数据、标签文字和标签照片；DeepSeek 可联网核对权威资料。"
                else
                    "尚未配置 AI Provider。配置后可由 AI 结合权威膳食指南做进一步解读；也可继续只使用本地规则分析。",
                fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = if (configured) onOpen else onOpenSettings) {
                Text(if (configured) "生成 AI 解读" else "去配置 Provider")
            }
        }
    }
}

@Composable
private fun ParseWarningsCard(list: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))
    ) {
        Column(Modifier.padding(12.dp)) {
            list.forEach {
                Text("• $it", fontSize = 13.sp, color = Color(0xFF92400E))
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Teal700)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun EnergyBlock(checks: List<RatioCheck>) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        checks.forEach { c ->
            val color = severityColor(c.severity)
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c.label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "%.1f%%".format(c.percent),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )
                }
                Spacer(Modifier.height(6.dp))
                RatioBar(percent = c.percent, color = color)
                Spacer(Modifier.height(4.dp))
                Text(c.msg, fontSize = 12.sp, color = Muted)
            }
        }
    }
}

@Composable
private fun RatioBar(percent: Double, color: Color) {
    val frac = (percent / 100.0).coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFFE2E8F0))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(color)
        )
    }
}

@Composable
private fun WarningsBlock(list: List<Advisory>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEach { w ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(severityColor(w.severity))
                )
                Spacer(Modifier.width(10.dp))
                Text(w.msg, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun DailyLimitBlock(result: AnalysisResult) {
    val dl = result.dailyLimit
    val binding = dl.binding
    Column {
        if (binding != null) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Teal700.copy(alpha = 0.10f))
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "主要限制：${binding.name}",
                        fontWeight = FontWeight.Bold,
                        color = Teal700
                    )
                    Spacer(Modifier.height(4.dp))
                    val servings = dl.maxServings
                    val servingSize = dl.servingSize
                    val extra = if (servings != null && servingSize != null)
                        "（约 %.1f 份，每份 %dg）".format(servings, servingSize.toInt())
                    else ""
                    Text(
                        "以本商品为当天唯一来源，每天建议不超过约 %dg%s".format(binding.maxGrams.toInt(), extra),
                        fontSize = 15.sp
                    )
                    Text(binding.advice, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        HorizontalDivider(color = CardBorder)
        Spacer(Modifier.height(8.dp))
        dl.items.forEach { item ->
            DailyLimitRow(item)
        }
    }
}

@Composable
private fun DailyLimitRow(item: DailyLimitItem) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.name, fontSize = 14.sp)
        Text(
            "≤ ${item.maxGrams.toInt()}g",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Teal700
        )
    }
}

@Composable
private fun NutrientTable(rows: List<NutrientRow>) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Text("项目", modifier = Modifier.weight(1.3f), fontSize = 12.sp, color = Muted)
            Text("每100g", modifier = Modifier.weight(1f), fontSize = 12.sp, color = Muted)
            Text("NRV%", modifier = Modifier.weight(0.8f), fontSize = 12.sp, color = Muted)
            Text("声称", modifier = Modifier.weight(1.2f), fontSize = 12.sp, color = Muted)
        }
        HorizontalDivider(color = CardBorder)
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(row.name, modifier = Modifier.weight(1.3f), fontSize = 14.sp)
                Text(
                    "${fmtNum(row.per100)}${row.unit}",
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp
                )
                Text(
                    row.nrvPercent?.let { "${fmtNum(it)}%" } ?: "-",
                    modifier = Modifier.weight(0.8f),
                    fontSize = 14.sp,
                    color = Muted
                )
                Box(modifier = Modifier.weight(1.2f)) {
                    val claim = row.claim
                    if (claim != null) {
                        AssistChip(
                            onClick = {},
                            label = { Text(claim.label, fontSize = 11.sp) },
                            colors = AssistChipDefaults.assistChipColors(
                                labelColor = severityColor(claim.severity)
                            )
                        )
                    }
                }
            }
            HorizontalDivider(color = CardBorder.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun SuggestionsBlock(list: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEachIndexed { i, s ->
            Row {
                Text("${i + 1}.", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Teal700)
                Spacer(Modifier.width(6.dp))
                Text(s, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun EmptyResult() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("未能识别到营养成分信息", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("请重拍，或从相册选一张更清晰的照片。", color = Muted, fontSize = 13.sp)
    }
}

private fun fmtNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)
