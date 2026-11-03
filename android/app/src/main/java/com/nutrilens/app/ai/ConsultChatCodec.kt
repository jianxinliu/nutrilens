package com.nutrilens.app.ai

import com.nutrilens.app.ai.AskQuestions.quoteJsonString

/**
 * 咨询会话消息的持久化编解码。
 *
 * 只保留「重新展示」和「继续对话」需要的字段：正文、思考、来源、配图、追问卡片、角色。
 * 工具调用细节、用量、耗时属于当次运行的诊断信息，不落盘（继续对话时模型也只看到压缩后的
 * 文本历史，因此不影响上下文）。
 */
internal object ConsultChatCodec {

    fun encode(messages: List<AiMessage>): String {
        val parts = ArrayList<String>(messages.size)
        for (m in messages) {
            if (m.hidden) continue
            val sources = m.sources.joinToString(",", "[", "]") { s ->
                "{\"title\":${quoteJsonString(s.title)},\"url\":${quoteJsonString(s.url)}}"
            }
            val cards = m.cards.joinToString(",", "[", "]") { quoteJsonString(it) }
            val image = m.imagePath?.let { "\"imagePath\":${quoteJsonString(it)}," } ?: ""
            parts += buildString {
                append("{")
                append("\"role\":").append(quoteJsonString(m.role)).append(",")
                append("\"content\":").append(quoteJsonString(m.content)).append(",")
                append("\"reasoning\":").append(quoteJsonString(m.reasoning)).append(",")
                append(image)
                append("\"cards\":").append(cards).append(",")
                append("\"sources\":").append(sources)
                append("}")
            }
        }
        return parts.joinToString(",", "[", "]")
    }

    fun decode(json: String): List<AiMessage> {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? List<*> ?: return emptyList()
        return root.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val role = m["role"] as? String ?: return@mapNotNull null
            val sources = (m["sources"] as? List<*>)?.mapNotNull { s ->
                val sm = s as? Map<*, *> ?: return@mapNotNull null
                val url = sm["url"] as? String ?: return@mapNotNull null
                AiSource(title = sm["title"] as? String ?: url, url = url)
            }.orEmpty()
            AiMessage(
                role = role,
                content = m["content"] as? String ?: "",
                reasoning = m["reasoning"] as? String ?: "",
                sources = sources,
                imagePath = m["imagePath"] as? String,
                cards = (m["cards"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            )
        }
    }
}
