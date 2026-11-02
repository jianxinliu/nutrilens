package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Good
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Surf
import com.nutrilens.app.ui.theme.Teal700
import com.nutrilens.app.ui.theme.Warn
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveRisk
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.IngredientInsights

private fun riskColor(risk: AdditiveRisk): Color = when (risk) {
    AdditiveRisk.LOW -> Good
    AdditiveRisk.NOTE -> Warn
    AdditiveRisk.CAUTION -> Bad
}

private fun riskLabel(risk: AdditiveRisk): String = when (risk) {
    AdditiveRisk.LOW -> "常规使用"
    AdditiveRisk.NOTE -> "需要了解"
    AdditiveRisk.CAUTION -> "特别留意"
}

/** 配料表识别结果页：成分清单 + 添加剂辨别 + 剂量原则说明。 */
@Composable
fun IngredientResultScreen(
    analysis: IngredientAnalysis?,
    imagePath: String? = null,
    productTitle: String? = null,
    source: com.nutrilens.app.vm.RecognitionSource? = null,
    memoryAlerts: List<com.nutrilens.app.vm.MemoryAlert> = emptyList(),
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit,
    aiConfigured: Boolean = false,
    onOpenAi: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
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
                productTitle?.takeIf { it.isNotBlank() }?.take(24) ?: "配料表分析",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (analysis == null || !analysis.ok) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("还没有配料表识别结果", color = Muted)
                Spacer(Modifier.height(8.dp))
                Text("请拍摄配料表，或从相册选择照片。", color = Muted, fontSize = 13.sp)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (imagePath != null) item { ScanImagePreview(imagePath) }
            source?.let { src -> item { com.nutrilens.app.ui.SourceNote(src) } }
            item { VerdictCard(analysis) }
            if (memoryAlerts.isNotEmpty()) item { com.nutrilens.app.ui.MemoryAlertCard(memoryAlerts) }
            if (analysis.insights.flags.isNotEmpty()) item { JudgeCard(analysis.insights) }
            item { IngredientAiCard(aiConfigured, onOpenAi, onOpenSettings) }
            item { SectionCard("成分清单（${analysis.items.size} 项）") {
                if (analysis.items.isEmpty()) {
                    Text("未拆出具体成分。", color = Muted, fontSize = 13.sp)
                } else {
                    analysis.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text("•", color = Muted, modifier = Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.text, fontSize = 14.sp)
                                if (item.additives.isNotEmpty()) {
                                    Text(
                                        item.additives.joinToString("、") { it.name },
                                        fontSize = 12.sp,
                                        color = Warn
                                    )
                                }
                            }
                        }
                    }
                }
            } }
            item {
                SectionCard("识别到的食品添加剂（${analysis.additives.size} 种）") {
                    Text(analysis.verdictSummary, fontSize = 12.sp, color = Muted)
                    Spacer(Modifier.height(8.dp))
                    if (analysis.additives.isEmpty()) {
                        Text("未识别到本库收录的常见食品添加剂。", color = Muted, fontSize = 13.sp)
                    } else {
                        analysis.additives.forEach { additive ->
                            AdditiveBrief(additive)
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = onOpenLibrary, modifier = Modifier.fillMaxWidth()) {
                        Text("打开食品添加剂百科")
                    }
                }
            }
            item { SectionCard("怎么科学看待添加剂") {
                Text(
                    "食品添加剂的安全性要结合“是否允许使用、使用范围、实际摄入量、个人情况”一起看，不能抛开剂量谈毒性。\n" +
                        "本页只做配料表信息提示，不代表产品有害或不安全；合规使用仍需注意总体饮食和摄入量。",
                    fontSize = 13.sp,
                    color = Muted
                )
            } }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

private fun levelColor(level: String): Color = when (level) {
    "bad" -> Bad
    "warn" -> Warn
    "good" -> Good
    "info" -> Teal700
    else -> Muted
}

@Composable
private fun VerdictCard(a: IngredientAnalysis) {
    val i = a.insights
    val color = levelColor(i.level)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(i.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = color)
            Spacer(Modifier.height(6.dp))
            Text(i.summary, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            if (i.allergens.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("致敏物质：${i.allergens.keys.joinToString("、")}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Bad)
            }
        }
    }
}

@Composable
private fun JudgeCard(i: IngredientInsights) {
    SectionCard("配料解读") {
        i.flags.forEachIndexed { idx, f ->
            if (idx > 0) Spacer(Modifier.height(10.dp))
            val c = levelColor(f.level)
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    when (f.level) { "bad" -> "高"; "warn" -> "注意"; "good" -> "好"; else -> "提示" },
                    fontSize = 11.sp, color = c,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(f.detail, fontSize = 13.sp)
                    if (f.source.isNotBlank()) Text("依据：${f.source}", fontSize = 11.sp, color = Muted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("配料按加入量从多到少排列（GB 7718-2011），排位只能说明相对多少，具体含量请看营养成分表。", fontSize = 12.sp, color = Muted)
    }
}

@Composable
private fun IngredientAiCard(configured: Boolean, onOpen: () -> Unit, onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Teal700.copy(alpha = 0.08f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("AI 配料表解读", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Teal700)
            Spacer(Modifier.height(6.dp))
            Text(
                if (configured)
                    "让 AI 结合本地判断、GB 2760 / GB 7718 和膳食指南，逐项解释主要配料和添加剂、这款食品适合谁、怎么吃。会发送配料文字和标签照片；DeepSeek 可联网核对国标与 WHO、JECFA 等资料。"
                else
                    "尚未配置 AI Provider。配置后可由 AI 进一步解读配料表；本地判断不受影响。",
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
private fun AdditiveBrief(a: Additive) {
    val color = riskColor(a.risk)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.06f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                riskLabel(a.risk),
                fontSize = 11.sp,
                color = color,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text("${a.category} · ${a.function}", fontSize = 12.sp, color = Muted)
        if (a.commonFoods.isNotEmpty()) {
            Text("常见于：${a.commonFoods.joinToString("、")}", fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(4.dp))
        Text("参考摄入：${a.adi}", fontSize = 12.sp, color = Muted)
        if (a.safetyNote.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(a.safetyNote, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Surf),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
