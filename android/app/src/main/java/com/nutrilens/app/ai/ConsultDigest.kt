package com.nutrilens.app.ai

import com.nutrilens.app.data.ConsultSessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 咨询记录摘要：给模型一个「知道自己以前聊过什么」的轻量入口。
 *
 * - [list] 只输出每段会话的一行摘要（编号/时间/标题），首次注入上下文时用，省 token。
 * - [detail] 把某段会话压成问答对，供模型用 get_consult 工具按需拉取。
 *
 * 全部本地计算，不额外调用模型。
 */
internal object ConsultDigest {

    private val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    fun list(sessions: List<ConsultSessionEntity>, limit: Int = 8): String {
        if (sessions.isEmpty()) return ""
        val head = sessions.take(limit).joinToString("\n") { s ->
            "#${s.id} ${fmt.format(Date(s.updatedAt))} ${s.title.ifBlank { "历史对话" }}"
        }
        val more = if (sessions.size > limit) "\n（还有 ${sessions.size - limit} 段更早的会话）" else ""
        return head + more
    }

    fun detail(messages: List<AiMessage>, maxChars: Int = 1200): String {
        val sb = StringBuilder()
        for (m in messages) {
            if (sb.length >= maxChars) break
            val text = m.content.trim()
            if (text.isEmpty()) continue
            when (m.role) {
                "user" -> append(sb, "问：" + oneLine(text, 80), maxChars)
                "assistant" -> append(sb, "答：" + oneLine(text, 160), maxChars)
            }
        }
        return sb.toString().trim()
    }

    fun firstQuestion(messages: List<AiMessage>, max: Int = 40): String =
        messages.firstOrNull { it.role == "user" && it.content.isNotBlank() }
            ?.let { oneLine(it.content, max) }.orEmpty()

    private fun oneLine(s: String, n: Int): String {
        val t = s.replace(Regex("\\s+"), " ").trim()
        return if (t.length <= n) t else t.take(n) + "…"
    }

    private fun append(sb: StringBuilder, line: String, max: Int) {
        if (sb.length >= max) return
        if (sb.isNotEmpty()) sb.append('\n')
        sb.append(line)
    }
}
