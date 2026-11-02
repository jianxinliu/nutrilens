package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Good
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Surf
import com.nutrilens.app.ui.theme.Warn
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.AdditiveRisk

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

/** 常用食品添加剂查询百科：可按名称/别名/INS 编号/食品类别搜索。 */
@Composable
fun AdditiveLibraryScreen(onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val results = remember(query) { AdditiveLibrary.search(query) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("食品添加剂百科", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            placeholder = { Text("搜名称、别名、E 编号，或直接搜“饮料”") },
            singleLine = true
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Warn.copy(alpha = 0.08f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        "先记住一句话：食品添加剂不能抛开剂量谈毒性。\n" +
                            "“允许使用”不等于“可以无限吃”，看到不熟悉的添加剂也不用恐慌；重点看产品是否正规、配料表整体结构和你自己的饮食总量。",
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            item {
                Text("共 ${results.size} 条", fontSize = 12.sp, color = Muted)
            }
            items(results, key = { it.id }) { additive ->
                AdditiveRow(
                    additive = additive,
                    expanded = expandedId == additive.id,
                    onClick = { expandedId = if (expandedId == additive.id) null else additive.id }
                )
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun AdditiveRow(additive: Additive, expanded: Boolean, onClick: () -> Unit) {
    val color = riskColor(additive.risk)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Surf),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(additive.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    riskLabel(additive.risk),
                    fontSize = 11.sp,
                    color = color,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(color.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(if (expanded) "收起" else "详情", fontSize = 12.sp, color = Muted)
            }
            Spacer(Modifier.height(6.dp))
            Text("${additive.category} · ${additive.function}", fontSize = 12.sp, color = Muted)
            if (additive.commonFoods.isNotEmpty()) {
                Text("常见于：${additive.commonFoods.joinToString("、")}", fontSize = 12.sp, color = Muted)
            }
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                if (additive.aliases.isNotEmpty()) {
                    Text("别名：${additive.aliases.joinToString("、")}", fontSize = 12.sp)
                }
                if (additive.ins.isNotBlank() && additive.ins != "—") {
                    Text("编号：${additive.ins}", fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text("参考摄入量：${additive.adi}", fontSize = 12.sp)
                if (additive.useNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("使用说明：${additive.useNote}", fontSize = 12.sp)
                }
                if (additive.safetyNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("安全提示：${additive.safetyNote}", fontSize = 12.sp)
                }
                if (additive.sensitiveGroups.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("需要特别留意：${additive.sensitiveGroups.joinToString("、")}", fontSize = 12.sp, color = Warn)
                }
                Spacer(Modifier.height(6.dp))
                Text("依据：${additive.sources.joinToString("；")}", fontSize = 11.sp, color = Muted)
            }
        }
    }
}
