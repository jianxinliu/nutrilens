package com.nutrilens.app.ai

/** AI 健康顾问对话状态。 */
data class AiChatState(
    val messages: List<AiMessage> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
) {
    val hasAnswer: Boolean get() = messages.any { it.role == "assistant" && it.content.isNotBlank() }
}
