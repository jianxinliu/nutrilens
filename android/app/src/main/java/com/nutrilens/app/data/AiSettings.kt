package com.nutrilens.app.data

/**
 * AI 解读 Provider 配置。
 *
 * 说明：OCR 与营养分析全部在端侧离线完成；只有用户主动点击「AI 解读 / 健康顾问」时，
 * 才会把当前食品的营养数据与标签文字发送到用户自己配置的 Provider（不会发送照片）。
 */
data class AiSettings(
    val provider: String = AiProviders.OFF,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val temperature: Double = 0.2,
    val maxTokens: Int = 1000
) {
    /** 是否已具备发起请求的基本条件（本地服务允许不填 API Key）。 */
    val isConfigured: Boolean
        get() = provider != AiProviders.OFF && baseUrl.isNotBlank() && model.isNotBlank()

    val providerLabel: String
        get() = AiProviders.label(provider)
}

object AiProviders {
    const val OFF = "off"
    const val OPENAI = "openai"
    const val DEEPSEEK = "deepseek"
    const val QWEN = "qwen"
    const val MOONSHOT = "moonshot"
    const val CUSTOM = "custom"

    data class Preset(
        val id: String,
        val label: String,
        val baseUrl: String,
        val model: String,
        val hint: String
    )

    val presets: List<Preset> = listOf(
        Preset(
            id = OPENAI,
            label = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            model = "gpt-4o-mini",
            hint = "OpenAI 官方接口（需可访问 openai.com）"
        ),
        Preset(
            id = DEEPSEEK,
            label = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            model = "deepseek-chat",
            hint = "DeepSeek 官方 OpenAI 兼容接口"
        ),
        Preset(
            id = QWEN,
            label = "通义千问",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            model = "qwen-plus",
            hint = "阿里云百炼 DashScope OpenAI 兼容模式"
        ),
        Preset(
            id = MOONSHOT,
            label = "Kimi",
            baseUrl = "https://api.moonshot.cn/v1",
            model = "moonshot-v1-8k",
            hint = "月之暗面 Kimi OpenAI 兼容接口"
        ),
        Preset(
            id = CUSTOM,
            label = "自定义 / 本地",
            baseUrl = "",
            model = "",
            hint = "任意 OpenAI 兼容服务，例如 http://192.168.1.10:11434/v1（可留空 Key）"
        )
    )

    fun label(id: String): String = when (id) {
        OFF -> "关闭"
        OPENAI -> "OpenAI"
        DEEPSEEK -> "DeepSeek"
        QWEN -> "通义千问"
        MOONSHOT -> "Kimi"
        CUSTOM -> "自定义 / 本地"
        else -> id
    }

    fun preset(id: String): Preset? = presets.firstOrNull { it.id == id }
}
