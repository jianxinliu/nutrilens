package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.theme.Spacing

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

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "AI 设置", subtitle = "回答方式", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            AppCard(containerColor = MaterialTheme.colorScheme.secondaryContainer, border = false) {
                Text(
                    if (ai.isConfigured) "DeepSeek 已就绪，这里只调回答方式。"
                    else "当前还没有可用模型。请在 android/dev.properties 写入对应 Key 后重新编译（debug=devAiKey，小米 release=prodJxKey）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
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
            AppCard {
                SettingRow(
                    title = "显示思考过程",
                    subtitle = "默认不显示；思考本身照常进行",
                    showChevron = false,
                    trailing = {
                        Switch(
                            checked = ai.showThinking,
                            onCheckedChange = { onChange(ai.copy(showThinking = it)) }
                        )
                    }
                )
            }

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
