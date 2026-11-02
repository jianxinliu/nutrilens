package com.nutrilens.app.ai

/**
 * AI 顾问对话状态。
 *
 * @param messages 已完成的对话（含工具调用与工具结果，按发给模型的顺序）。
 * @param streaming 正在生成的这次回答新增的消息（思考、检索、部分回答），完成后并入 messages。
 */
data class AiChatState(
    val messages: List<AiMessage> = emptyList(),
    val streaming: List<AiMessage> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** 模型发起的结构化提问，用户回答后清空。 */
    val pendingAsk: AskRequest? = null,
    /** 被跳过的关键信息（年龄/性别/过敏等），界面固定提示一行，避免只靠模型自觉。 */
    val importantSkipped: List<String> = emptyList()
) {
    val hasAnswer: Boolean get() = messages.any { it.role == "assistant" && it.toolCalls.isEmpty() && it.content.isNotBlank() }
}
