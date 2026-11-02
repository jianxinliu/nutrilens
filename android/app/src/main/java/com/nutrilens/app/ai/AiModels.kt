package com.nutrilens.app.ai

/** 模型发起的一次工具调用（OpenAI tool_calls 格式）。 */
data class AiToolCall(val id: String, val name: String, val arguments: String)

/** 联网搜索返回的一条资料，用于界面展示和「参考来源」。 */
data class AiSource(
    val title: String,
    val url: String,
    val site: String = "",
    val date: String = "",
    /** DeepSeek Search 的权威度分级 0–4，≥3 为高权威；-1 未知。 */
    val authority: Int = -1
)

/**
 * 对话中的一条消息，和 OpenAI Chat Completions 的消息一一对应。
 *
 * - user：[imagePath] 不为空时随消息附带标签照片（仅支持视觉的模型）。
 * - assistant：[reasoning] 为思考过程；[toolCalls] 不为空表示这一轮在调用工具。
 *   带工具的多轮对话里，DeepSeek 要求把之前每一轮的 reasoning_content 原样传回，所以这里要保留。
 * - tool：[toolCallId] 对应调用；[sources] 是给界面展示的搜索结果，[content] 是给模型看的正文。
 */
data class AiMessage(
    val role: String,
    val content: String,
    val reasoning: String = "",
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val toolQuery: String? = null,
    val sources: List<AiSource> = emptyList(),
    val imagePath: String? = null,
    /** 只用于发给模型、不在界面显示的消息（例如首轮的解读指令）。 */
    val hidden: Boolean = false,
    /** 本轮回答耗时（毫秒），只用于界面。 */
    val elapsedMs: Long = 0
)
