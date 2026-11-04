package com.nutrilens.app.ai

/**
 * 给一段咨询生成短标题，用于历史列表。
 * 标题由模型概括，比首句提问更能说明这段对话在聊什么。
 */
object ConsultTitles {

    val TIMEOUT_MS = 15_000
    val MAX_TOKENS = 40

    val SYSTEM_PROMPT = """
你负责给一段健康饮食咨询起标题，方便用户以后翻找。
只输出标题本身：8–14 个汉字，概括用户真正关心的事，不要引号、书名号、句号或「咨询」「对话」这类词，不要换行，不要解释。
示例：孩子能喝这款饮料吗 → 儿童含糖饮料选择
""".trimIndent()

    fun userText(messages: List<AiMessage>): String = buildString {
        appendLine("对话内容：")
        messages.filter { !it.hidden && it.content.isNotBlank() && it.toolCalls.isEmpty() }
            .take(6)
            .forEach { m ->
                val text = m.content.replace("\n", " ").take(120)
                appendLine(if (m.role == "user") "用户：$text" else "助手：$text")
            }
        append("请给出标题。")
    }

    /** 去掉引号、多余空白与超长内容；无法得到有效标题时返回 null。 */
    fun parse(text: String?): String? {
        val cleaned = text.orEmpty()
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .trim()
            .trim('"', '\'', '“', '”', '‘', '’', '《', '》', '。', '.', '：', ':')
            .replace(Regex("\\s+"), "")
        return cleaned.takeIf { it.length in 2..24 }
    }
}
