package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.theme.FontSize
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.ThemeMode

/**
 * 「我的」设置枢纽：记忆、AI 设置、外观、用量、关于。
 * 只放导航与关键状态，具体配置进入二级页面。
 */
@Composable
fun ProfileScreen(
    memoryCount: Int,
    memoryEnabled: Boolean,
    memoryConsentAsked: Boolean,
    aiProviderLabel: String,
    aiConfigured: Boolean,
    usageSummary: String,
    themeMode: String,
    fontSize: String,
    onOpenMemory: () -> Unit,
    onSetMemoryEnabled: (Boolean) -> Unit,
    onMarkConsentAsked: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenAbout: () -> Unit
) {
    var showMemoryConsent by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
            .padding(bottom = Spacing.xxxl)
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Text("我的", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "记忆、模型与外观",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xxs)
        )

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("数据与记忆")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "我的记忆",
                subtitle = if (memoryCount > 0) "已记住 $memoryCount 条 · 点此查看修改" else "记住你的健康状况、饮食目标与忌口",
                icon = Icons.Filled.Psychology,
                onClick = onOpenMemory,
                showChevron = false,
                trailing = {
                    Switch(
                        checked = memoryEnabled,
                        onCheckedChange = { on ->
                            if (on && !memoryConsentAsked) showMemoryConsent = true else onSetMemoryEnabled(on)
                        }
                    )
                }
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("AI 解读 / 健康顾问")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "AI 设置",
                subtitle = if (aiConfigured) aiProviderLabel else "未配置 · 点此选择模型",
                icon = Icons.Filled.AutoAwesome,
                onClick = onOpenAiSettings
            )
            AppDivider()
            SettingRow(
                title = "AI 费用与用量",
                subtitle = usageSummary.ifBlank { "查看每次调用的 token 与估算费用" },
                icon = Icons.Filled.BarChart,
                onClick = onOpenUsage
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("通用")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "外观",
                subtitle = "${ThemeMode.fromKey(themeMode).label} · 字体${FontSize.fromKey(fontSize).label}",
                icon = Icons.Filled.Palette,
                onClick = onOpenAppearance
            )
            AppDivider()
            SettingRow(
                title = "关于食鉴",
                subtitle = "依据、隐私与免责声明",
                icon = Icons.Filled.Info,
                onClick = onOpenAbout
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        Text(
            "记忆只存本机；咨询内容会发给所配置的 AI 服务商。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showMemoryConsent) {
        AlertDialog(
            onDismissRequest = { showMemoryConsent = false },
            title = { Text("开启记忆") },
            text = {
                Text(
                    "开启后，我会记住你的健康状况、饮食目标和忌口，回答与扫描提醒更贴合你。\n\n记忆只存在这台手机上，可随时修改或删除。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onMarkConsentAsked()
                    onSetMemoryEnabled(true)
                    showMemoryConsent = false
                }) { Text("开启") }
            },
            dismissButton = { TextButton(onClick = { showMemoryConsent = false }) { Text("暂不") } }
        )
    }
}
