package com.nutrilens.app.ui.screens

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nutrilens.app.ai.BaseUrlPolicy
import com.nutrilens.app.ai.draftAiSettings
import com.nutrilens.app.data.AiProviders
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing

/**
 * AI 设置页：Provider、模型、看图识别、思考深度、回答语言与系统提示词。
 * 只负责 AI 相关配置；入口、外观、用量、关于在「我的」页。
 */
@Composable
fun AiSettingsScreen(
    ai: AiSettings,
    testingAi: Boolean,
    testMessage: String?,
    onSave: (AiSettings) -> Unit,
    onTest: (AiSettings) -> Unit,
    onDismissTest: () -> Unit,
    onSavePrompt: (String) -> Unit,
    models: List<String>,
    modelsLoading: Boolean,
    modelsError: String?,
    onLoadModels: (AiSettings, Boolean) -> Unit,
    onResetModels: (AiSettings) -> Unit,
    onBack: () -> Unit
) {
    var provider by remember(ai) { mutableStateOf(ai.provider) }
    var baseUrl by remember(ai) { mutableStateOf(ai.baseUrl) }
    var apiKey by remember(ai) { mutableStateOf(ai.apiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var model by remember(ai) { mutableStateOf(ai.model) }
    var temperatureText by remember(ai) { mutableStateOf(ai.temperature.toString()) }
    var maxTokensText by remember(ai) { mutableStateOf(ai.maxTokens.toString()) }
    var thinking by remember(ai) { mutableStateOf(ai.thinking) }
    var webSearch by remember(ai) { mutableStateOf(ai.webSearch) }
    var aiRecognition by remember(ai) { mutableStateOf(ai.aiRecognition) }
    var language by remember(ai) { mutableStateOf(ai.language) }
    var showThinking by remember(ai) { mutableStateOf(ai.showThinking) }
    var answerStyle by remember(ai) { mutableStateOf(ai.answerStyle) }
    var showPrompt by remember { mutableStateOf(false) }
    var showAdvanced by remember(ai) { mutableStateOf(ai.provider == AiProviders.CUSTOM) }

    fun draft() = draftAiSettings(
        base = ai,
        provider = provider,
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        temperature = temperatureText.toDoubleOrNull() ?: 0.2,
        maxTokens = maxTokensText.toIntOrNull() ?: 8000,
        thinking = thinking,
        webSearch = webSearch,
        aiRecognition = aiRecognition,
        language = language,
        showThinking = showThinking,
        answerStyle = answerStyle
    )

    fun selectProvider(id: String) {
        provider = id
        val preset = AiProviders.preset(id)
        if (preset != null && id != AiProviders.CUSTOM) {
            baseUrl = preset.baseUrl
            model = preset.model
        }
        onResetModels(draft())
    }

    // 改动是否还没保存：返回时先问一句，避免静默丢掉刚填的 Key 与模型
    val dirty = provider != ai.provider ||
        baseUrl != ai.baseUrl ||
        apiKey != ai.apiKey ||
        model != ai.model ||
        temperatureText != ai.temperature.toString() ||
        maxTokensText != ai.maxTokens.toString() ||
        thinking != ai.thinking ||
        webSearch != ai.webSearch ||
        aiRecognition != ai.aiRecognition ||
        language != ai.language ||
        showThinking != ai.showThinking ||
        answerStyle != ai.answerStyle
    var showDiscard by remember { mutableStateOf(false) }
    val requestBack = { if (dirty) showDiscard = true else onBack() }
    BackHandler(enabled = dirty) { showDiscard = true }

    // 键盘弹出时按 IME 高度留白，否则底部的保存按钮会被挡住
    Column(Modifier.fillMaxSize().imePadding()) {
        AppTopBar(title = "AI 设置", subtitle = "识别与解读使用的模型", onBack = requestBack)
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
                    "填入 API Key 就能开始。推荐 DeepSeek，支持看图识别标签。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(Modifier.height(Spacing.lg))
            AppCard {
                ProviderPicker(provider = provider, onSelect = ::selectProvider)

                if (provider == AiProviders.OFF) {
                    Spacer(Modifier.height(Spacing.lg))
                    PrimaryButton(
                        text = "保存（关闭 AI）",
                        onClick = { onSave(draft()) }
                    )
                } else {
                    Spacer(Modifier.height(Spacing.lg))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        placeholder = { Text("粘贴你的 API Key") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showApiKey) "隐藏 API Key" else "显示 API Key",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        shape = Radius.mdShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (model.isBlank()) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            "该服务商还没有默认模型，请展开下方「高级设置」填写模型名称。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        PrimaryButton(
                            text = if (testingAi) "测试中…" else "保存设置",
                            onClick = { onSave(draft()) },
                            enabled = baseUrl.isNotBlank() && model.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "测试连接",
                            onClick = { onTest(draft()) },
                            enabled = baseUrl.isNotBlank() && model.isNotBlank() && !testingAi,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (testingAi) {
                        Spacer(Modifier.height(Spacing.sm))
                        CircularProgressIndicator(Modifier.height(18.dp).width(18.dp))
                    }
                }
            }

            if (provider != AiProviders.OFF) {
                Spacer(Modifier.height(Spacing.lg))
                AppCard {
                    SectionToggle(
                        title = "高级设置",
                        subtitle = "Base URL、模型、参数与回答风格",
                        expanded = showAdvanced,
                        onClick = { showAdvanced = !showAdvanced }
                    )
                    if (showAdvanced) {
                        Spacer(Modifier.height(Spacing.md))
                        AppOutlinedField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = "Base URL",
                            placeholder = "https://api.deepseek.com/v1",
                            keyboardType = KeyboardType.Uri,
                            onClear = { baseUrl = "" }
                        )
                        if (baseUrl.trim().startsWith("http://") && BaseUrlPolicy.validate(baseUrl) != null) {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                "http 只允许本机或局域网地址，公网请改用 https。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(Spacing.md))
                        ModelPicker(
                            model = model,
                            onModelChange = { model = it },
                            models = models,
                            loading = modelsLoading,
                            error = modelsError,
                            canFetch = baseUrl.isNotBlank() && apiKey.isNotBlank(),
                            supportsVision = { id -> draft().copy(model = id).supportsVision },
                            onLoad = { force -> onLoadModels(draft(), force) }
                        )
                        Spacer(Modifier.height(Spacing.md))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            OutlinedTextField(
                                value = temperatureText,
                                onValueChange = { temperatureText = it },
                                label = { Text("Temperature") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = Radius.mdShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = maxTokensText,
                                onValueChange = { maxTokensText = it },
                                label = { Text("Max tokens") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = Radius.mdShape,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val d = draft()
                        Spacer(Modifier.height(Spacing.lg))
                        ToggleRow(
                            title = "AI 看图识别",
                            desc = if (d.supportsVision) "拍照后由 AI 直接读标签" else "当前模型不支持看图，无法识别",
                            checked = aiRecognition && d.supportsVision,
                            enabled = d.supportsVision,
                            onChange = { aiRecognition = it }
                        )
                        if (d.isDeepSeek) {
                            ToggleRow(
                                title = "联网检索",
                                desc = "解读时可检索国标、WHO 等资料并给出链接",
                                checked = webSearch,
                                enabled = true,
                                onChange = { webSearch = it }
                            )
                        }

                        Spacer(Modifier.height(Spacing.lg))
                        ChoiceTitle("思考深度", "越深越准，但更慢")
                        SegmentedControl(
                            options = listOf("关闭", "低", "高", "最强"),
                            selectedIndex = listOf(
                                AiSettings.THINKING_OFF, AiSettings.THINKING_LOW,
                                AiSettings.THINKING_HIGH, AiSettings.THINKING_MAX
                            ).indexOf(thinking).coerceAtLeast(0),
                            onSelect = { idx ->
                                thinking = listOf(
                                    AiSettings.THINKING_OFF, AiSettings.THINKING_LOW,
                                    AiSettings.THINKING_HIGH, AiSettings.THINKING_MAX
                                )[idx]
                            }
                        )

                        Spacer(Modifier.height(Spacing.lg))
                        ToggleRow(
                            title = "显示思考过程",
                            desc = "默认不显示。思考本身照常进行，只影响是否展示",
                            checked = showThinking,
                            enabled = true,
                            onChange = { showThinking = it }
                        )

                        Spacer(Modifier.height(Spacing.lg))
                        ChoiceTitle("回答风格", "同样的判断，不同的说话方式")
                        SegmentedControl(
                            options = listOf("平实中立", "亲切耐心", "严谨专业", "简洁直接"),
                            selectedIndex = listOf(
                                AiSettings.STYLE_BALANCED, AiSettings.STYLE_FRIENDLY,
                                AiSettings.STYLE_PROFESSIONAL, AiSettings.STYLE_CONCISE
                            ).indexOf(answerStyle).coerceAtLeast(0),
                            onSelect = { idx ->
                                answerStyle = listOf(
                                    AiSettings.STYLE_BALANCED, AiSettings.STYLE_FRIENDLY,
                                    AiSettings.STYLE_PROFESSIONAL, AiSettings.STYLE_CONCISE
                                )[idx]
                            }
                        )

                        Spacer(Modifier.height(Spacing.lg))
                        ChoiceTitle("回答语言", "问答与追问卡片使用同一语言")
                        SegmentedControl(
                            options = listOf("跟随系统", "中文", "English"),
                            selectedIndex = listOf(
                                AiSettings.LANG_AUTO, AiSettings.LANG_ZH, AiSettings.LANG_EN
                            ).indexOf(language).coerceAtLeast(0),
                            onSelect = { idx ->
                                language = listOf(AiSettings.LANG_AUTO, AiSettings.LANG_ZH, AiSettings.LANG_EN)[idx]
                            }
                        )

                        Spacer(Modifier.height(Spacing.lg))
                        SecondaryButton(
                            text = if (ai.customPrompt.isBlank()) "查看 / 修改系统提示词" else "系统提示词（已自定义）",
                            onClick = { showPrompt = true }
                        )
                    }
                }
            }

            testMessage?.let { msg ->
                Spacer(Modifier.height(Spacing.md))
                val ok = msg.contains("成功")
                AppCard(
                    containerColor = if (ok) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                    border = false
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissTest) { Text("知道了") }
                    }
                }
            }
        }
    }

    if (showPrompt) {
        val default = com.nutrilens.app.ai.AgentPrompt.SYSTEM_PROMPT
        var text by remember(ai.customPrompt) { mutableStateOf(ai.customPrompt.ifBlank { default }) }
        Dialog(onDismissRequest = { showPrompt = false }) {
            Surface(shape = Radius.xlShape, color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                Column(Modifier.padding(Spacing.lg)) {
                    Text(
                        "系统提示词",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "用于营养与配料解读、健康咨询；保存后新对话生效。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.md))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
                        shape = Radius.mdShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp)
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { text = default; onSavePrompt(""); showPrompt = false }) {
                            Icon(
                                Icons.Filled.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(Spacing.xxs))
                            Text("恢复默认")
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { showPrompt = false }, shape = Radius.mdShape) {
                            Text("取消")
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        Button(
                            onClick = { onSavePrompt(text); showPrompt = false },
                            enabled = text.isNotBlank(),
                            shape = Radius.mdShape
                        ) {
                            Text("保存")
                        }
                    }
                }
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("还有改动没保存") },
            text = { Text("离开后这次填写的设置会丢失。") },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; onBack() }) { Text("放弃改动") }
            },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text("继续编辑") } }
        )
    }
}

@Composable
private fun ChoiceTitle(title: String, hint: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(Spacing.sm))
}

/** 带清除按钮的单行输入框。 */
@Composable
private fun AppOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    onClear: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = Radius.mdShape,
        trailingIcon = if (value.isNotEmpty() && onClear != null) {
            {
                TextButton(onClick = onClear) {
                    Text("清除", style = MaterialTheme.typography.labelMedium)
                }
            }
        } else null,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Spacing.sm))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** 可展开/收起的设置分组标题。 */
@Composable
private fun SectionToggle(title: String, subtitle: String, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (expanded) "收起" else "展开",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Provider 下拉选择。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ProviderPicker(provider: String, onSelect: (String) -> Unit) {
    val options = listOf(Triple(AiProviders.OFF, "关闭（仅本地规则分析）", "完全不联网，只显示本地计算与建议。")) +
        AiProviders.presets.map { Triple(it.id, it.label, it.hint) }
    val current = options.firstOrNull { it.first == provider } ?: options.first()
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(Radius.mdShape)
                .border(
                    width = if (expanded) 1.5.dp else 1.dp,
                    color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = Radius.mdShape
                )
                .clickable { expanded = true }
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "AI 服务商",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(current.second, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            options.forEach { (id, label, hint) ->
                val selected = id == provider
                val isOff = id == AiProviders.OFF
                androidx.compose.material3.DropdownMenuItem(
                    modifier = Modifier.background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent
                    ),
                    leadingIcon = {
                        Icon(
                            if (isOff) Icons.Filled.CloudOff else Icons.Filled.Cloud,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    text = {
                        Column {
                            Text(
                                label,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    },
                    trailingIcon = if (selected) {
                        { Icon(Icons.Filled.Check, contentDescription = "已选", tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    onClick = { expanded = false; onSelect(id) }
                )
                if (isOff) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    Spacer(Modifier.height(Spacing.xs))
    Text(current.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** 模型下拉：默认按服务商自动带出且只读，可下拉改选或点「编辑」手填自定义名称。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(
    model: String,
    onModelChange: (String) -> Unit,
    models: List<String>,
    loading: Boolean,
    error: String?,
    canFetch: Boolean,
    supportsVision: (String) -> Boolean,
    onLoad: (force: Boolean) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var editable by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    Column {
    androidx.compose.material3.ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { open ->
            expanded = open
            if (open && models.isEmpty() && !loading && canFetch) onLoad(false)
        }
    ) {
        OutlinedTextField(
            value = model,
            onValueChange = { if (editable) onModelChange(it) },
            readOnly = !editable,
            label = { Text("模型名称") },
            placeholder = { Text("deepseek-flash") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = if (editable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            ),
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = Radius.mdShape,
            modifier = Modifier.menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when {
                loading -> androidx.compose.material3.DropdownMenuItem(
                    text = { Text("加载中…", fontSize = 13.sp) },
                    onClick = {}, enabled = false
                )
                error != null -> androidx.compose.material3.DropdownMenuItem(
                    text = { Text("拉取失败：$error", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 3) },
                    onClick = {}, enabled = false
                )
                models.isEmpty() -> androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(
                            if (canFetch) "暂无列表，可刷新或直接输入" else "填好 Base URL 和 Key 后可拉取，也可直接输入",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {}, enabled = false
                )
            }
            models.forEach { id ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                id, fontSize = 14.sp,
                                fontWeight = if (id == model.trim()) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (supportsVision(id)) {
                                Spacer(Modifier.width(8.dp))
                                Text("看图", fontSize = 11.sp, color = primary)
                            }
                        }
                    },
                    onClick = { expanded = false; onModelChange(id) }
                )
            }
            if (!loading) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("刷新列表", fontSize = 13.sp, color = primary) },
                    onClick = { onLoad(true) },
                    enabled = canFetch
                )
            }
        }
    }
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (editable) "可直接输入自定义模型名称" else "已按服务商自动填好，需要时可手动改",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { editable = !editable }) {
                Text(if (editable) "完成" else "编辑")
            }
        }
    }
}
