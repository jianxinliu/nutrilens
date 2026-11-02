package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700

@Composable
fun AboutScreen(onSetEngine: (String) -> Unit) {
    var engine by remember { mutableStateOf("onnx") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("食鉴 NutriLens", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Teal700)
        Text("版本 1.3（营养成分 / 配料表离线识别 · 添加剂百科 · 可选 AI 健康解读）", fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(12.dp))
        Text(
            "看懂食品标签，吃得心里有数。扫描营养成分表即可评估供能比是否合理、是否高钠高糖高脂，并给出每天建议摄入上限与食用提示；扫描配料表可拆出成分、标出常见食品添加剂，并可在「添加剂」页查询常见添加剂的作用、常见食品与安全说明。",
            fontSize = 14.sp
        )
        Spacer(Modifier.height(18.dp))

        SectionTitle("识别引擎")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
        ) {
            Column {
                EngineOption(
                    title = "PaddleOCR PP-OCRv4（端侧离线，内置）",
                    desc = "百度开源模型（det+rec）经 ONNX 转换后随 App 打包，本机推理，完全离线、不上传图片，开箱即用。",
                    selected = engine == "onnx",
                    onSelect = { engine = "onnx"; onSetEngine("onnx") }
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("隐私说明")
        Text(
            "未配置 AI 时，拍照识别与营养分析全部在手机本地完成，照片不会上传，应用完全不联网。\n\nAI 为可选项：在「设置」中配置 Provider 后，开启「AI 看图识别」时拍照会把标签照片发给该 Provider 识别（失败自动改用本地识别）；点击「AI 解读」时会发送营养数据、标签文字和标签照片。开启联网检索时，AI 生成的搜索词会发送到 DeepSeek 搜索服务。",
            fontSize = 14.sp
        )

        Spacer(Modifier.height(18.dp))
        SectionTitle("免责声明")
        Text(
            "营养分析依据中国《预包装食品营养标签通则》(GB 28050) 与膳食指南进行估算；食品添加剂资料依据 GB 2760-2024 及 JECFA/EFSA 公开评估整理。结果仅供参考，不能替代医生或注册营养师的专业建议。",
            fontSize = 13.sp, color = Muted
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Teal700)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun EngineOption(title: String, desc: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(desc, fontSize = 12.sp, color = Muted)
        }
    }
}
