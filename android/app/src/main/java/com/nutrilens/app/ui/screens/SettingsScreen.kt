package com.nutrilens.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
    onDismissTest: () -> Unit
) {
    var provider by remember(ai) { mutableStateOf(ai.provider) }
    var baseUrl by remember(ai) { mutableStateOf(ai.baseUrl) }
    var apiKey by remember(ai) { mutableStateOf(ai.apiKey) }
    var model by remember(ai) { mutableStateOf(ai.model) }
    var temperatureText by remember(ai) { mutableStateOf(ai.temperature.toString()) }
    var maxTokensText by remember(ai) { mutableStateOf(ai.maxTokens.toString()) }
    var showPrompt by remember { mutableStateOf(false) }

    fun draft() = AiSettings(
        provider = provider,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
        temperature = temperatureText.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.2,
        maxTokens = maxTokensText.toIntOrNull()?.coerceIn(64, 4096) ?: 1000
    )

    fun selectProvider(id: String) {
        provider = id
        val preset = AiProviders.preset(id)
        if (preset != null && id != AiProviders.CUSTOM) {
            baseUrl = preset.baseUrl
            model = preset.model
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Teal700)
        Text("AI 解读 Provider、识别引擎与隐私说明", fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(16.dp))

        SectionTitle("AI 解读 / 健康顾问")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "AI 解读是可选功能。拍照识别与营养分析始终在本机离线完成；只有当你主动点击「AI 解读 / 健康顾问」时，才会把当前食品的营养数据和标签文字发送到你下面配置的 Provider。不会上传照片。",
                    fontSize = 13.sp,
                    color = Muted
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = CardBorder)
                Spacer(Modifier.height(6.dp))

                ProviderOption(
                    title = "关闭（仅本地规则分析）",
                    desc = "完全不联网，只显示本地计算与建议。",
                    selected = provider == AiProviders.OFF,
                    onSelect = { selectProvider(AiProviders.OFF) }
                )
                AiProviders.presets.forEach { preset ->
                    ProviderOption(
                        title = preset.label,
                        desc = preset.hint,
                        selected = provider == preset.id,
                        onSelect = { selectProvider(preset.id) }
                    )
                }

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
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("模型名称") },
                        placeholder = { Text("deepseek-chat") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                        "提示：Base URL 填到 /v1 即可，应用会自动拼接 /chat/completions。API Key 仅保存在本机。",
                        fontSize = 11.sp,
                        color = Muted
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { onSave(draft()) }) { Text("保存设置（关闭 AI）") }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { showPrompt = true }) { Text("查看系统提示词（功能 / 责任 / 原则）") }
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
        SectionTitle("识别引擎")
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column {
                ProviderOption(
                    title = "PaddleOCR PP-OCRv4（端侧离线，内置）",
                    desc = "百度开源模型经 ONNX 转换后随 App 打包，本机推理，完全离线，不上传图片。",
                    selected = true,
                    onSelect = {}
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("隐私与数据")
        Text(
            "• OCR 识别与营养分析：全部在手机本地完成。\n• AI 解读（可选）：仅在你点击时，将当前食品标签文字与本地计算出的营养数据发送给你配置的 Provider；不会发送照片。\n• API Key 仅保存在本机应用私有存储中，不会上传到除你配置的 Provider 之外的任何地方。",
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

    if (showPrompt) {
        AlertDialog(
            onDismissRequest = { showPrompt = false },
            title = { Text("健康顾问系统提示词") },
            text = {
                SelectionContainer {
                    Text(
                        text = HealthAdvisorPrompt.SYSTEM_PROMPT,
                        fontSize = 11.sp,
                        modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showPrompt = false }) { Text("关闭") } }
        )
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
