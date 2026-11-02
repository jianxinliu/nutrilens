package com.nutrilens.app.ai

/**
 * 咨询对话的上下文控制：省 token、保持前缀稳定以命中缓存。
 *
 * DeepSeek 的上下文缓存按请求前缀匹配（约 128 token 一块），前缀任何一个字变了，后面全部未命中。所以：
 * 1. 请求顺序固定为：静态系统提示词（所有对话共用）→ 本次标签上下文 + 日期 → 对话历史；
 *    日期、标签数据这类会变的内容不放进第一条系统消息。
 * 2. 已结束的轮次按固定规则压缩（见 [compact]），压缩结果只取决于历史本身，
 *    连续追问时前面的前缀保持不变。
 * 3. 思考强度在一次对话内不变（改 reasoning_effort 会导致缓存全部失效，已实测）。
 */
object ChatContext {

    /** 超过这么多轮后，只保留第一轮（带照片的解读）和最近 [KEEP_RECENT_TURNS] 轮。 */
    const val MAX_TURNS = 8
    const val KEEP_RECENT_TURNS = 5

    /**
     * 压缩已经完成的对话历史（不包含正在进行的这一轮里的工具调用）：
     * - 去掉每轮的思考过程（reasoning）：一轮动辄上万字，对后续回答价值很小；实测不传回也不会报错；
     * - 去掉中间的工具调用与检索结果：结论和引用已写在最终回答里，检索原文动辄几千字；
     * - 轮数过多时只留第一轮 + 最近几轮，中间用一句说明代替。
     */
    fun compact(history: List<AiMessage>): List<AiMessage> {
        val slim = history.mapNotNull { m ->
            when {
                m.role == "tool" -> null
                m.role == "assistant" && m.toolCalls.isNotEmpty() -> null
                m.role == "assistant" && m.content.isBlank() -> null
                m.role == "assistant" -> AiMessage("assistant", m.content)
                m.role == "user" -> AiMessage("user", m.content, imagePath = m.imagePath)
                else -> null
            }
        }
        // 按用户消息切分成轮
        val turns = ArrayList<MutableList<AiMessage>>()
        for (m in slim) {
            if (m.role == "user" || turns.isEmpty()) turns.add(mutableListOf(m)) else turns.last().add(m)
        }
        if (turns.size <= MAX_TURNS) return turns.flatten()
        // 每次多省略 3 轮：省略点不会每轮都移动，之后几轮追问的前缀仍能命中缓存
        val excess = turns.size - 1 - KEEP_RECENT_TURNS
        val dropped = minOf(turns.size - 2, ((excess + 2) / 3) * 3)
        val out = ArrayList<AiMessage>()
        out += turns.first()
        out += AiMessage("user", "（中间省略了 $dropped 轮较早的问答）")
        out += AiMessage("assistant", "好的。")
        turns.drop(1 + dropped).forEach { out += it }
        return out
    }
}
