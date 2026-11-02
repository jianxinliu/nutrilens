package com.nutrilens.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.HealthAdvisorPrompt
import com.nutrilens.app.data.AiProviders
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700

@Composable
fun SettingsScreen(
    ai: AiSettings,
    testingAi: Boolean,
    testMessage: String?,
    onSave: (AiSettings) -> Unit,
    onTest: (AiSettings) -> Unit,
    onDismissTest: () -> Unit,
    onOpenUsage: () -> Unit = {},
    usageSummary: String = "",
    onOpenAbout: () -> Unit = {},
    onSavePrompt: (String) -> Unit = {},
    models: List<String> = emptyList(),
    modelsLoading: Boolean = false,
    modelsError: String? = null,
    onLoadModels: (AiSettings, Boolean) -> Unit = { _, _ -> },
    onResetModels: (AiSettings) -> Unit = {},
    memoryCount: Int = 0,
    memoryEnabled: Boolean = false,
    memoryConsentAsked: Boolean = false,
    onOpenMemory: () -> Unit = {},
    onSetMemoryEnabled: (Boolean) -> Unit = {},
    onMarkConsentAsked: () -> Unit = {}
) {
    var provider by remember(ai) { mutableStateOf(ai.provider) }
    var baseUrl by remember(ai) { mutableStateOf(ai.baseUrl) }
    var apiKey by remember(ai) { mutableStateOf(ai.apiKey) }
    var model by remember(ai) { mutableStateOf(ai.model) }
    var temperatureText by remember(ai) { mutableStateOf(ai.temperature.toString()) }
    var maxTokensText by remember(ai) { mutableStateOf(ai.maxTokens.toString()) }
    var thinking by remember(ai) { mutableStateOf(ai.thinking) }
    var webSearch by remember(ai) { mutableStateOf(ai.webSearch) }
    var aiRecognition by remember(ai) { mutableStateOf(ai.aiRecognition) }
    var language by remember(ai) { mutableStateOf(ai.language) }
    var showPrompt by remember { mutableStateOf(false) }
    var showMemoryConsent by remember { mutableStateOf(false) }

    fun draft() = AiSettings(
        provider = provider,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
        temperature = temperatureText.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.2,
        maxTokens = maxTokensText.toIntOrNull()?.coerceIn(256, 64_000) ?: 8000,
        thinking = thinking,
        webSearch = webSearch,
        aiRecognition = aiRecognition,
        language = language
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Teal700)
        Text("AI Provider、模型选择与隐私说明", fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAbout),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("关于食鉴", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("版本、依据与免责声明", fontSize = 12.sp, color = Muted)
                }
                Text("查看 ›", color = Teal700, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenMemory),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("我的记忆", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        if (memoryCount > 0) "已记住 $memoryCount 条 · 点此查看与修改" else "记住你的健康状况、饮食目标和忌口",
                        fontSize = 12.sp, color = Muted
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = memoryEnabled,
                    onCheckedChange = { on ->
                        if (on && !memoryConsentAsked) showMemoryConsent = true else onSetMemoryEnabled(on)
                    }
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        SectionTitle("AI 解读 / 健康顾问")
        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenUsage),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("AI 费用与用量", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(usageSummary.ifBlank { "查看每次 AI 调用的 token 与估算费用" }, fontSize = 12.sp, color = Muted)
                }
                Text("查看 ›", color = Teal700, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "识别依赖 AI 看图：拍照后会把标签照片发给 Provider 识别，请选择支持看图的模型（推荐 DeepSeek deepseek-flash：看图、深度思考、联网检索都支持）。点击「AI 解读」时，会发送营养数据、标签文字和标签照片。",
                    fontSize = 13.sp,
                    color = Muted
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = CardBorder)
                Spacer(Modifier.height(6.dp))

                ProviderPicker(provider = provider, onSelect = ::selectProvider)

                if (provider != AiProviders.OFF) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = CardBorder)
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL（OpenAI 兼容）") },
                        placeholder = { Text("https://api.deepseek.com/v1") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key（本地服务可留空）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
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
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = temperatureText,
                            onValueChange = { temperatureText = it },
                            label = { Text("Temperature") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxTokensText,
                            onValueChange = { maxTokensText = it },
                            label = { Text("Max tokens") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val d = draft()
                    Spacer(Modifier.height(12.dp))
                    ToggleRow(
                        title = "AI 看图识别",
                        desc = if (d.supportsVision) "拍照后由 AI 直接读标签（约 2–4 秒）。" else "当前模型不支持看图，无法用来识别标签。",
                        checked = aiRecognition && d.supportsVision,
                        enabled = d.supportsVision,
                        onChange = { aiRecognition = it }
                    )
                    if (d.isDeepSeek) {
                        ToggleRow(
                            title = "联网检索权威资料",
                            desc = "解读和追问时，AI 可搜索国标、WHO、JECFA、EFSA 等资料并给出链接（DeepSeek Search API，约 ¥0.005/次）。",
                            checked = webSearch,
                            enabled = true,
                            onChange = { webSearch = it }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("思考深度", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("思考越深越准，但更慢。识别标签时始终不思考。", fontSize = 11.sp, color = Muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                AiSettings.THINKING_OFF to "关闭",
                                AiSettings.THINKING_LOW to "低",
                                AiSettings.THINKING_HIGH to "高",
                                AiSettings.THINKING_MAX to "最强"
                            ).forEach { (id, label) ->
                                FilterChip(selected = thinking == id, onClick = { thinking = id }, label = { Text(label, fontSize = 12.sp) })
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("回答语言", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("问答和追问卡片默认跟随系统语言。", fontSize = 11.sp, color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AiSettings.LANG_AUTO to "跟随系统",
                            AiSettings.LANG_ZH to "中文",
                            AiSettings.LANG_EN to "English"
                        ).forEach { (id, label) ->
                            FilterChip(selected = language == id, onClick = { language = id }, label = { Text(label, fontSize = 12.sp) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { onSave(draft()) },
                            enabled = baseUrl.isNotBlank() && model.isNotBlank()
                        ) { Text("保存设置") }
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { onTest(draft()) },
                            enabled = baseUrl.isNotBlank() && model.isNotBlank() && !testingAi
                        ) { Text("测试连接") }
                        if (testingAi) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "提示：Base URL 填到 /v1 即可，应用会自动拼接 /chat/completions。API Key 仅保存在本机。开启深度思考时 Max tokens 同时包含思考和回答，建议 ≥8000。",
                        fontSize = 11.sp,
                        color = Muted
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onSave(draft()) }) { Text("保存设置（关闭 AI）") }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { showPrompt = true }) {
                    Text(if (ai.customPrompt.isBlank()) "查看 / 修改系统提示词" else "修改系统提示词（已自定义）")
                }
            }
        }

        testMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (msg.contains("成功")) Color(0xFFECFDF5) else Color(0xFFFEF2F2)
                ),
                border = BorderStroke(1.dp, if (msg.contains("成功")) Color(0xFF86EFAC) else Color(0xFFFCA5A5))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissTest) { Text("知道了") }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("隐私与数据")
        Text(
            "• 识别：拍照后把标签照片发送给你配置的 Provider，用于读取营养表和配料表；照片不落云端，历史图片只存本机。\n• AI 解读：仅在你点击时，发送标签文字、本地计算出的营养数据和标签照片；开启联网检索时，AI 生成的搜索词会发送到 DeepSeek 搜索服务。\n• API Key 仅保存在本机应用私有存储中，不会上传到除你配置的 Provider 之外的任何地方。\n• 用户记忆（健康状况、饮食目标、忌口等）：只保存在本机数据库；识别或咨询时，相关记忆会作为参考随请求发送给你配置的 AI 服务商。可在「我的记忆」中随时修改或删除。",
            fontSize = 13.sp
        )

        Spacer(Modifier.height(20.dp))
        SectionTitle("免责声明")
        Text(
            "本应用的营养分析依据中国《预包装食品营养标签通则》(GB 28050-2011) 与膳食指南进行估算。AI 生成内容仅供参考，不能替代医生、注册营养师或临床药师的个体化诊疗建议。如你有慢性疾病、处于孕期/哺乳期或正在服药，请咨询专业人员。",
            fontSize = 12.sp,
            color = Muted
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showMemoryConsent) {
        AlertDialog(
            onDismissRequest = { showMemoryConsent = false },
            title = { Text("开启记忆") },
            text = {
                Text(
                    "开启后，我会记住你的健康状况、饮食目标和忌口，回答和扫描提醒会更贴合你。\n\n" +
                        "记忆只存在这台手机上，可随时修改或删除。"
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

    if (showPrompt) {
        val default = com.nutrilens.app.ai.AgentPrompt.SYSTEM_PROMPT
        var text by remember(ai.customPrompt) { mutableStateOf(ai.customPrompt.ifBlank { default }) }
        AlertDialog(
            onDismissRequest = { showPrompt = false },
            title = { Text("健康咨询系统提示词") },
            text = {
                Column {
                    Text(
                        "用于营养解读、配料解读和健康咨询。保存后新对话生效；未写追问卡片格式时会自动补上。",
                        fontSize = 11.sp, color = Muted
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 420.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onSavePrompt(text); showPrompt = false }, enabled = text.isNotBlank()) { Text("保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { text = default; onSavePrompt(""); showPrompt = false }) { Text("恢复默认") }
                    TextButton(onClick = { showPrompt = false }) { Text("取消") }
                }
            }
        )
    }
}

/** Provider 下拉选择：收起时只显示当前项和说明。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ProviderPicker(provider: String, onSelect: (String) -> Unit) {
    val options = listOf(Triple(AiProviders.OFF, "关闭（仅本地规则分析）", "完全不联网，只显示本地计算与建议。")) +
        AiProviders.presets.map { Triple(it.id, it.label, it.hint) }
    val current = options.firstOrNull { it.first == provider } ?: options.first()
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.material3.ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = current.second,
            onValueChange = {},
            readOnly = true,
            label = { Text("AI Provider") },
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, label, hint) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Column {
                            Text(label, fontSize = 14.sp, fontWeight = if (id == provider) FontWeight.Bold else FontWeight.Normal)
                            Text(hint, fontSize = 11.sp, color = Muted, maxLines = 2)
                        }
                    },
                    onClick = { expanded = false; onSelect(id) }
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(current.third, fontSize = 12.sp, color = Muted)
}

/**
 * 模型下拉：列表从提供商 /models 拉取；输入框仍可手填（自定义或本地服务可能拉不到列表）。
 * 展开时列表为空且地址、Key 已填，就自动拉一次。
 */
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
    androidx.compose.material3.ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { open ->
            expanded = open
            if (open && models.isEmpty() && !loading && canFetch) onLoad(false)
        }
    ) {
        OutlinedTextField(
            value = model,
            onValueChange = onModelChange,
            label = { Text("模型名称") },
            placeholder = { Text("deepseek-flash") },
            singleLine = true,
            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when {
                loading -> androidx.compose.material3.DropdownMenuItem(
                    text = { Text("加载中…", fontSize = 13.sp, color = Muted) },
                    onClick = {}, enabled = false
                )
                error != null -> androidx.compose.material3.DropdownMenuItem(
                    text = { Text("拉取失败：$error", fontSize = 12.sp, color = Color(0xFFC62828), maxLines = 3) },
                    onClick = {}, enabled = false
                )
                models.isEmpty() -> androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(
                            if (canFetch) "暂无列表，可点「刷新列表」或直接输入" else "填好 Base URL 和 API Key 后可拉取列表，也可直接输入",
                            fontSize = 12.sp, color = Muted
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
                                Text("看图", fontSize = 11.sp, color = Teal700)
                            }
                        }
                    },
                    onClick = { expanded = false; onModelChange(id) }
                )
            }
            if (!loading) {
                HorizontalDivider(color = CardBorder)
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("刷新列表", fontSize = 13.sp, color = Teal700) },
                    onClick = { onLoad(true) },
                    enabled = canFetch
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Teal700)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ProviderOption(title: String, desc: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(desc, fontSize = 11.sp, color = Muted)
        }
    }
}

@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(desc, fontSize = 11.sp, color = Muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
