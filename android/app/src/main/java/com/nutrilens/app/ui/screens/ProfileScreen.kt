package com.nutrilens.app.ui.screens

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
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
    customFoodCount: Int = 0,
    customFoods: List<com.nutrilens.engine.MealFood> = emptyList(),
    onDeleteCustomFood: (String) -> Unit = {},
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
    var showCustomFoods by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingIncremental by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { onExportBackup(it, false, pendingIncremental) } }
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
            SettingRow(
                title = "AI 补充的食物",
                subtitle = if (customFoodCount > 0) "本地库没有、由 AI 查证补充 $customFoodCount 条 · 点此查看删除" else "识别到新食物时会自动查证并加入本地库",
                icon = Icons.Filled.AutoAwesome,
                onClick = { showCustomFoods = true }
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
        SectionHeader("备份与恢复")
        AppCard(contentPadding = 0.dp) {
            SettingRow(
                title = "导出备份",
                subtitle = if (lastBackupAt > 0)
                    "上次备份：${java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA).format(java.util.Date(lastBackupAt))} · 支持增量"
                else "记录、记忆、照片与设置打包成 zip，默认存到「下载/NutriLens」，也可另存到其他位置",
                icon = Icons.Filled.CloudUpload,
                onClick = { showExportDialog = true },
                showChevron = false
            )
            AppDivider()
            SettingRow(
                title = "从备份恢复",
                subtitle = "选择之前导出的 zip，记录与记忆会追加进来",
                icon = Icons.Filled.CloudUpload,
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                showChevron = false
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "卸载或换手机前请先导出备份：卸载会清空本地记录、记忆和照片，且无法恢复。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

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

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出备份") },
            text = {
                Text(
                    (if (lastBackupAt > 0)
                        "增量备份只包含上次备份之后新增的记录和记忆，文件更小、更快。\n\n"
                    else "会打包全部记录、记忆、标签照片和 AI/外观设置（不含 API Key），之后可改为增量备份。\n\n") +
                        "默认保存到系统「下载/NutriLens」文件夹，不需要选择位置；如需存到别处，点「另存为…」。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    val inc = lastBackupAt > 0
                    onPrepareExport(inc) { onExportBackupDefault(false, inc) }
                }) { Text(if (lastBackupAt > 0) "仅导出新增" else "全量导出") }
            },
            dismissButton = {
                Row {
                    if (lastBackupAt > 0) {
                        TextButton(onClick = {
                            showExportDialog = false
                            onExportBackupDefault(false, false)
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

    if (showCustomFoods) {
        AlertDialog(
            onDismissRequest = { showCustomFoods = false },
            title = { Text("AI 补充的食物") },
            text = {
                if (customFoods.isEmpty()) {
                    Text("还没有 AI 补充的食物。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(customFoods) { f ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(f.name, style = MaterialTheme.typography.bodyMedium)
                                    Text("每100g 约 ${f.per100g.kcal.toInt()} 千卡 · ${f.category}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onDeleteCustomFood(f.id) }) { Text("删除") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomFoods = false }) { Text("关闭") } }
        )
    }
}
