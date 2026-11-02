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
import com.nutrilens.app.ui.theme.Warn
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveRisk
import com.nutrilens.engine.IngredientAnalysis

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
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("配料表分析", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        if (analysis == null || !analysis.ok) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("还没有配料表识别结果", color = Muted)
                Spacer(Modifier.height(8.dp))
                Text("请拍摄配料表，或在“手动输入”里粘贴配料表文字。", color = Muted, fontSize = 13.sp)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (imagePath != null) item { ScanImagePreview(imagePath) }
            item { VerdictCard(analysis) }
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

@Composable
private fun VerdictCard(a: IngredientAnalysis) {
    val color = when (a.verdictLevel) {
        "caution" -> Bad
        "note" -> Warn
        "low" -> Good
        else -> Muted
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(a.verdictTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = color)
            Spacer(Modifier.height(6.dp))
            Text(a.verdictSummary, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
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
