package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings

/**
 * 由设置页的编辑态构造待保存的 [AiSettings]。
 *
 * 设置页只编辑其中一部分字段，未编辑的字段（如自定义提示词）必须原样保留，
 * 否则「保存」会把用户之前写过、但当前页面上没有显示的配置清掉。
 */
internal fun draftAiSettings(
    base: AiSettings,
    provider: String,
    baseUrl: String,
    apiKey: String,
    model: String,
    temperature: Double,
    maxTokens: Int,
    thinking: String,
    webSearch: Boolean,
    aiRecognition: Boolean,
    language: String,
    showThinking: Boolean,
    answerStyle: String
): AiSettings = base.copy(
    provider = provider,
    baseUrl = baseUrl.trim(),
    apiKey = apiKey.trim(),
    model = model.trim(),
    temperature = temperature.coerceIn(0.0, 2.0),
    maxTokens = maxTokens.coerceIn(256, 64_000),
    thinking = thinking,
    webSearch = webSearch,
    aiRecognition = aiRecognition,
    language = language,
    showThinking = showThinking,
    answerStyle = answerStyle
)
