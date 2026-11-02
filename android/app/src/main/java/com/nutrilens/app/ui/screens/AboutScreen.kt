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
fun AboutScreen() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("食鉴 NutriLens", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Teal700)
        Text("版本 1.3（AI 看图识别 · 营养成分与配料表分析 · 添加剂百科 · AI 健康解读）", fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(12.dp))
        Text(
            "看懂食品标签，吃得心里有数。扫描营养成分表即可评估供能比是否合理、是否高钠高糖高脂，并给出每天建议摄入上限与食用提示；扫描配料表可拆出成分、标出常见食品添加剂，并可在「添加剂」页查询常见添加剂的作用、常见食品与安全说明。",
            fontSize = 14.sp
        )
        Spacer(Modifier.height(18.dp))

        Spacer(Modifier.height(18.dp))
        SectionTitle("隐私说明")
        Text(
            "识别依赖 AI 看图：拍照后标签照片会发送给你在「设置」里配置的 AI 服务商（推荐 DeepSeek），用于识别。App 不保存照片到云端，历史记录里的图片只留在本机。\n\n点击「AI 解读」或进入「咨询」时，会发送营养数据、标签文字和标签照片；开启联网检索时，AI 生成的搜索词会发送到 DeepSeek 搜索服务。记忆只保存在本机。",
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

