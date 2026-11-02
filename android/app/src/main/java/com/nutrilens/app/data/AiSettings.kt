package com.nutrilens.app.data

/**
 * AI 解读 Provider 配置。
 *
 * 说明：默认全部在端侧离线完成。用户配置 Provider 后：
 * - 「AI 识别」开启且模型支持看图时，拍照后把标签照片发给 Provider 识别；
 * - 「AI 解读 / 咨询」会发送营养数据、标签文字，以及（模型支持看图时）标签照片。
 */
data class AiSettings(
    val provider: String = AiProviders.OFF,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val temperature: Double = 0.2,
    val maxTokens: Int = 8000,
    /** 思考深度：off / low / high / max。只对支持思考模式的模型（DeepSeek）生效；默认「低」，速度与质量更均衡。 */
    val thinking: String = THINKING_LOW,
    /** 是否在界面上展示思考过程。默认不展示（思考本身照常进行），只影响显示。 */
    val showThinking: Boolean = false,
    /** 回答风格/人格：balanced = 平实中立，friendly = 亲切耐心，professional = 严谨专业，concise = 简洁直接。 */
    val answerStyle: String = STYLE_BALANCED,
    /** 咨询时允许模型联网搜索权威资料（DeepSeek Search API）。 */
    val webSearch: Boolean = true,
    /** 拍照后用 AI 识别标签（App 不再内置本地 OCR）。 */
    val aiRecognition: Boolean = true,
    /** 用户自定义的咨询系统提示词；空表示用内置提示词。 */
    val customPrompt: String = "",
    /** 回答语言：auto = 跟随系统，zh = 中文，en = English。 */
    val language: String = LANG_AUTO
) {
    /** 是否已具备发起请求的基本条件（本地服务允许不填 API Key）。 */
    val isConfigured: Boolean
        get() = provider != AiProviders.OFF && baseUrl.isNotBlank() && model.isNotBlank()

    /** 官方 DeepSeek 接口：支持思考模式参数和 Search / Fetch API。 */
    val isDeepSeek: Boolean
        get() = provider == AiProviders.DEEPSEEK || baseUrl.contains("api.deepseek.com")

    /** 模型能否接收图片。DeepSeek 只有 deepseek-flash 支持看图；其他 Provider 按常见视觉模型名判断。 */
    val supportsVision: Boolean
        get() {
            val m = model.lowercase()
            if (isDeepSeek) return m.contains("flash") || m == "deepseek-chat"
            return listOf("gpt-4o", "gpt-4.1", "gpt-5", "vl", "vision", "omni", "kimi-k2", "moonshot-v1-8k-vision", "gemini", "claude")
                .any { m.contains(it) }
        }

    val canUseWebSearch: Boolean get() = isConfigured && isDeepSeek && webSearch && apiKey.isNotBlank()
    val canRecognize: Boolean get() = isConfigured && aiRecognition && supportsVision

    /** AI 页标题下的能力说明，例如「看图 · 深度思考 · 联网检索」。 */
    val capabilityLabel: String get() = buildList {
        if (supportsVision) add("看图")
        if (isDeepSeek && thinking != THINKING_OFF) add(if (thinking == THINKING_MAX) "深度思考(最强)" else "深度思考")
        if (canUseWebSearch) add("联网检索")
    }.joinToString(" · ")

    companion object {
        const val LANG_AUTO = "auto"
        const val LANG_ZH = "zh"
        const val LANG_EN = "en"

        const val STYLE_BALANCED = "balanced"
        const val STYLE_FRIENDLY = "friendly"
        const val STYLE_PROFESSIONAL = "professional"
        const val STYLE_CONCISE = "concise"

        const val THINKING_OFF = "off"
        const val THINKING_LOW = "low"
        const val THINKING_HIGH = "high"
        const val THINKING_MAX = "max"
    }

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
            model = "deepseek-flash",
            hint = "DeepSeek V4.1 Flash：能看图识别标签、思考模式、联网检索权威资料（推荐）"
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
