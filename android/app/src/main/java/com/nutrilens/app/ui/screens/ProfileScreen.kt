package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.ui.Alignment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.BuildConfig
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.FontSize
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.ThemeMode
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.extraColors

/**
 * 「我的」设置枢纽：记忆、AI 设置、外观、用量、关于。
 * 只放导航与关键状态，具体配置进入二级页面。
 */
@Composable
fun ProfileScreen(
    memoryCount: Int,
    memoryPendingChoices: Int = 0,
    memoryEnabled: Boolean,
    memoryConsentAsked: Boolean,
    aiProviderLabel: String,
    aiConfigured: Boolean,
    usageSummary: String,
    themeMode: String,
    fontSize: String,
    visualStyle: String = VisualStyle.BENTO.key,
    onOpenMemory: () -> Unit,
    onOpenBodyMetrics: () -> Unit = {},
    onSetMemoryEnabled: (Boolean) -> Unit,
    onMarkConsentAsked: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenAbout: () -> Unit,
    onExportBackup: (android.net.Uri, Boolean, Boolean) -> Unit,
    onExportBackupDefault: (Boolean, Boolean) -> Unit,
    onPrepareExport: (Boolean, () -> Unit) -> Unit,
    onImportBackup: (android.net.Uri) -> Unit,
    lastBackupAt: Long = 0L
) {
    var showMemoryConsent by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    // 备份默认带上 API Key：换机后不用重填，文件由用户自己保管
    var includeApiKeyInBackup by remember { mutableStateOf(true) }
    var pendingIncremental by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { onExportBackup(it, includeApiKeyInBackup, pendingIncremental) } }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { onImportBackup(it) } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
            .padding(bottom = Spacing.xxxl)
    ) {
        Spacer(Modifier.height(Spacing.lg))
        Text(
            "食鉴 · 个人中心",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "我的",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(
                text = if (aiConfigured) "AI 已就绪" else "待配置 AI",
                tone = if (aiConfigured) StatusTone.SUCCESS else StatusTone.WARNING
            )
        }
        Text(
            "记忆、模型偏好与数据备份",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xxs)
        )

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("数据与记忆")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "我的记忆",
                subtitle = memoryEntrySubtitle(memoryCount, memoryPendingChoices),
                icon = Icons.Rounded.Psychology,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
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

        Spacer(Modifier.height(Spacing.sm))
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "身体指标",
                subtitle = "体重、腰围、血压、血糖、尿酸，自己记自己看",
                icon = Icons.Rounded.Favorite,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
                onClick = onOpenBodyMetrics
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("AI 解读 / 健康顾问")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "AI 设置",
                subtitle = if (aiConfigured) "$aiProviderLabel · 回答方式" else "尚未就绪 · 私用构建需内置 Key",
                icon = Icons.Rounded.AutoAwesome,
                iconTint = MaterialTheme.extraColors.warmAccent,
                iconContainer = MaterialTheme.extraColors.warmContainer,
                onClick = onOpenAiSettings
            )
            AppDivider()
            SettingRow(
                title = "AI 费用与用量",
                subtitle = usageSummary.ifBlank { "查看每次调用的 token 与估算费用" },
                icon = Icons.Rounded.BarChart,
                iconTint = MaterialTheme.extraColors.info,
                iconContainer = MaterialTheme.extraColors.infoContainer,
                onClick = onOpenUsage
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("备份与恢复")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "导出备份",
                subtitle = if (lastBackupAt > 0)
                    "上次备份：${java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA).format(java.util.Date(lastBackupAt))} · 支持增量"
                else "打包记录、记忆、照片与设置，默认存到「下载/NutriLens」",
                icon = Icons.Rounded.CloudUpload,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
                onClick = { showExportDialog = true },
                showChevron = false
            )
            AppDivider()
            SettingRow(
                title = "从备份恢复",
                subtitle = "选择之前导出的 zip，追加记录与记忆并恢复设置",
                icon = Icons.Rounded.CloudDownload,
                iconTint = MaterialTheme.extraColors.warmAccent,
                iconContainer = MaterialTheme.extraColors.warmContainer,
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                showChevron = false
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        EditorialNoteCard(containerColor = MaterialTheme.extraColors.warmContainer.copy(alpha = 0.45f)) {
            Text(
                "卸载或换机前请先导出备份",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.extraColors.onWarmContainer
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "卸载会清空本地记录、记忆和照片且无法恢复，建议定期导出。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        SectionHeader("通用")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "外观",
                subtitle = "${VisualStyle.fromKey(visualStyle).label} · ${ThemeMode.fromKey(themeMode).label} · 字体${FontSize.fromKey(fontSize).label}",
                icon = Icons.Rounded.Palette,
                iconTint = MaterialTheme.extraColors.info,
                iconContainer = MaterialTheme.extraColors.infoContainer,
                onClick = onOpenAppearance
            )
            AppDivider()
            SettingRow(
                title = "关于食鉴",
                subtitle = "版本 ${BuildConfig.VERSION_NAME}",
                icon = Icons.Rounded.Info,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                iconContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = onOpenAbout
            )
        }

        Spacer(Modifier.height(Spacing.lg))
        EditorialNoteCard {
            Text(
                PRIVACY_FOOTNOTE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出备份") },
            text = {
                Column {
                    Text(
                        (if (lastBackupAt > 0)
                            "增量备份只包含上次备份之后新增的记录和记忆，文件更小、更快。\n\n"
                        else "会打包全部记录、记忆、照片、AI 用量与费用、AI 点评、AI 设置、外观、记忆开关与整理记录、饮水杯量、饮食模式与自定义食品标准，之后可改为增量备份。\n\n") +
                            "默认保存到系统「下载/NutriLens」文件夹，不需要选择位置；如需存到别处，点「另存为…」。"
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeApiKeyInBackup,
                            onCheckedChange = { includeApiKeyInBackup = it }
                        )
                        Text(
                            "把 API Key 一起写进备份（换机后免重填；文件请勿外传）",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    val inc = lastBackupAt > 0
                    onPrepareExport(inc) { onExportBackupDefault(includeApiKeyInBackup, inc) }
                }) { Text(if (lastBackupAt > 0) "仅导出新增" else "全量导出") }
            },
            dismissButton = {
                Row {
                    if (lastBackupAt > 0) {
                        TextButton(onClick = {
                            showExportDialog = false
                            onExportBackupDefault(includeApiKeyInBackup, false)
                        }) { Text("全量导出") }
                    }
                    TextButton(onClick = {
                        showExportDialog = false
                        pendingIncremental = false
                        exportLauncher.launch(com.nutrilens.app.data.Backup.DEFAULT_FILE_NAME)
                    }) { Text("另存为…") }
                    TextButton(onClick = { showExportDialog = false }) { Text("取消") }
                }
            }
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

/** 「我的记忆」入口的副标题；有需要用户取舍的版本时优先提示。 */
internal fun memoryEntrySubtitle(count: Int, pendingChoices: Int): String = when {
    count <= 0 -> "记住你的健康状况、饮食目标与忌口"
    pendingChoices > 0 -> "已记住 $count 条 · $pendingChoices 处说法不一样，等你确认"
    else -> "已记住 $count 条 · 点此查看修改"
}

/** 隐私说明，「我的」页脚与「关于」页共用：留在本机的和会发出去的都要说到。 */
internal const val PRIVACY_FOOTNOTE =
    "数据都保存在本机；用到 AI 时，拍的照片、你的提问，以及相关的饮食记录和记忆摘要会发给 AI 服务商。"
