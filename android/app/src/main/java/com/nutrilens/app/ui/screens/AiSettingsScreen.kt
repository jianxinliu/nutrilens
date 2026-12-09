package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.ScrollProgressBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors

/**
 * AI 偏好：只调回答方式。连接信息由编译期内置 Key 负责，改动即时保存。
 */
@Composable
fun AiSettingsScreen(
    ai: AiSettings,
    onChange: (AiSettings) -> Unit,
    onBack: () -> Unit
) {
    val thinkingOptions = listOf(
        AiSettings.THINKING_OFF,
        AiSettings.THINKING_LOW,
        AiSettings.THINKING_HIGH,
        AiSettings.THINKING_MAX
    )
    val styleOptions = listOf(
        AiSettings.STYLE_BALANCED,
        AiSettings.STYLE_FRIENDLY,
        AiSettings.STYLE_PROFESSIONAL,
        AiSettings.STYLE_CONCISE
    )
    val scrollState = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "AI 设置", subtitle = "回答方式", onBack = onBack)
        ScrollProgressBar(scrollState = scrollState)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            AppCard(
                containerColor = MaterialTheme.extraColors.editorialSurface,
                elevated = false,
                accentGradientBorder = true
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuroraThinkingOrb(size = 20.dp)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        "模型状态",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(
                        text = if (ai.isConfigured) "已就绪" else "待配置",
                        tone = if (ai.isConfigured) StatusTone.SUCCESS else StatusTone.WARNING
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    aiStatusText(ai.isConfigured),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "思考深度", subtitle = "越深越准，但更慢")
            SegmentedControl(
                options = listOf("关闭", "低", "高", "最强"),
                selectedIndex = thinkingOptions.indexOf(ai.thinking).coerceAtLeast(0),
                onSelect = { idx -> onChange(ai.copy(thinking = thinkingOptions[idx])) }
            )

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "思考过程", subtitle = "默认不显示；思考本身照常进行")
            SegmentedControl(
                options = listOf("关闭", "显示"),
                selectedIndex = if (ai.showThinking) 1 else 0,
                onSelect = { idx -> onChange(ai.copy(showThinking = idx == 1)) }
            )

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "回答风格", subtitle = "同样的判断，不同的说话方式")
            SegmentedControl(
                options = listOf("平实中立", "亲切耐心", "严谨专业", "简洁直接"),
                selectedIndex = styleOptions.indexOf(ai.answerStyle).coerceAtLeast(0),
                onSelect = { idx -> onChange(ai.copy(answerStyle = styleOptions[idx])) }
            )
        }
    }
}

/** 页头状态说明。使用者是家人，不可用时只告诉他们找谁。 */
internal fun aiStatusText(configured: Boolean): String =
    if (configured) "DeepSeek 已就绪，这里只调回答方式。"
    else "AI 功能暂时不可用，请联系帮你安装的人。"
