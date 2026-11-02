package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "关于食鉴", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            Text("食鉴 NutriLens", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                "版本 1.3 · AI 看图识别 · 营养与配料分析",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.lg))
            AppCard {
                Text(
                    "看懂食品标签，吃得心里有数。扫描营养成分表即可评估供能比、是否高钠高糖高脂，并给出每日建议上限；扫描配料表可拆出成分、标出常见添加剂。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("隐私说明")
            AppCard {
                Text(
                    "识别依赖 AI 看图：拍照后标签照片会发送给你配置的 AI 服务商，用于识别；历史记录里的图片只留在本机。\n\n点击「AI 解读」或进入「咨询」时，会发送营养数据、标签文字与照片；开启联网检索时，AI 生成的搜索词会发送给搜索服务。记忆只保存在本机。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("免责声明")
            AppCard {
                Text(
                    "营养分析依据《预包装食品营养标签通则》(GB 28050) 与膳食指南估算；添加剂资料依据 GB 2760-2024 及 JECFA/EFSA 公开评估整理。结果仅供参考，不能替代医生或注册营养师的专业建议。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
