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

    /** 超过这么多轮后，把较早的轮次压成摘要，保留第一轮（带照片的解读）和最近 [KEEP_RECENT_TURNS] 轮。 */
    const val MAX_TURNS = 8
    const val KEEP_RECENT_TURNS = 5

    /** 较早轮次摘要的总字数上限（中文按字符计）。 */
    const val SUMMARY_MAX_CHARS = 900

    /** 单条摘要里问题、回答各自的截断长度。 */
    private const val QUESTION_CHARS = 40
    private const val ANSWER_CHARS = 70

    /**
     * 摘要提权关键词：含这些词的问答在预算紧张时优先保留（半 query-aware，仍确定性）。
     * 覆盖过敏/忌口/疾病/人生阶段等短事实，避免被「从最早丢」裁掉。
     */
    internal val PRIORITY_KEYWORDS = listOf(
        "过敏", "不耐受", "忌口", "不吃", "不能吃", "乳糖", "麸质", "花生",
        "怀孕", "孕期", "哺乳", "备孕", "减脂", "增肌", "糖尿病", "高血压",
        "肾病", "痛风", "儿童", "老人", "素食", "蛋奶", "海鲜", "大豆"
    )

    /**
     * 压缩已经完成的对话历史（不包含正在进行的这一轮里的工具调用）：
     * - 去掉每轮的思考过程（reasoning）：一轮动辄上万字，对后续回答价值很小；实测不传回也不会报错；
     * - 去掉中间的工具调用与检索结果：结论和引用已写在最终回答里，检索原文动辄几千字；
     * - 轮数过多时，较早的轮次压成「问 → 答要点」摘要（而不是直接丢弃），
     *   避免追问到后面丢掉前面说过的忌口、过敏、结论等关键信息。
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
        val droppedTurns = turns.subList(1, 1 + dropped)
        val out = ArrayList<AiMessage>()
        out += turns.first()
        out += AiMessage("user", summaryText(droppedTurns, dropped))
        out += AiMessage("assistant", "好的，我已了解前面这些内容。")
        turns.drop(1 + dropped).forEach { out += it }
        return out
    }

    /**
     * 把较早的若干轮压成一段摘要：每轮一行「问：… → 答：…」。
     * 超预算时优先保留含 [PRIORITY_KEYWORDS] 的问答（仍确定性：关键词集合固定），
     * 其余仍按时间从最早开始丢，保证同输入同输出、前缀缓存稳定。
     */
    internal fun summaryText(droppedTurns: List<List<AiMessage>>, dropped: Int): String {
        data class Row(val index: Int, val line: String, val priority: Boolean)
        val rows = ArrayList<Row>()
        droppedTurns.forEachIndexed { idx, turn ->
            val qRaw = turn.firstOrNull { it.role == "user" }?.content?.let { clean(it) }.orEmpty()
            val aRaw = turn.lastOrNull { it.role == "assistant" }?.content?.let { clean(it) }.orEmpty()
            if (qRaw.isBlank() && aRaw.isBlank()) return@forEachIndexed
            val q = if (qRaw.isBlank()) null else clip(qRaw, QUESTION_CHARS)
            val a = if (aRaw.isBlank()) null else clip(aRaw, ANSWER_CHARS)
            val line = buildString {
                if (!q.isNullOrBlank()) append("问：").append(q)
                if (!a.isNullOrBlank()) {
                    if (!q.isNullOrBlank()) append(" → ")
                    append("答：").append(a)
                }
            }
            val hay = qRaw + " " + aRaw
            val priority = PRIORITY_KEYWORDS.any { hay.contains(it) }
            rows += Row(idx, line, priority)
        }
        // 先尽量塞入优先行（按原顺序），再按时间从新到旧填普通行
        val selected = linkedSetOf<Int>()
        var used = 0
        fun tryAdd(row: Row): Boolean {
            if (row.index in selected) return false
            if (used + row.line.length > SUMMARY_MAX_CHARS) return false
            selected += row.index
            used += row.line.length
            return true
        }
        rows.filter { it.priority }.forEach { tryAdd(it) }
        rows.asReversed().forEach { tryAdd(it) }
        val kept = rows.filter { it.index in selected }.sortedBy { it.index }.map { it.line }
        val omittedEarlier = rows.size - kept.size
        val head = "（较早的 $dropped 轮对话已压缩为摘要，供你保持上下文）"
        val tail = if (omittedEarlier > 0) "\n…另有 $omittedEarlier 轮更早的问答已省略。" else ""
        return head + "\n" + kept.joinToString("\n") + tail
    }

    /** 去掉 Markdown 标记、卡片行、换行，压成一行便于摘要。 */
    internal fun clean(text: String): String {
        val body = AgentPrompt.splitCards(text).first
        return body
            .replace(Regex("(?m)^\\s*#{1,6}\\s*"), "")
            .replace(Regex("[*_`>]"), "")
            .replace(Regex("(?m)^\\s*[-•]\\s*"), "")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("（[^）]{0,20}）$"), "")
            .trim()
    }

    /** 按句号/分号截断到不超过 [max] 个字，尽量不截半个句子。 */
    internal fun clip(text: String, max: Int): String {
        if (text.length <= max) return text
        val head = text.take(max)
        val cut = head.indexOfLast { it == '。' || it == '；' || it == '！' || it == '？' }
        return if (cut >= max / 3) head.take(cut + 1) else head.trimEnd() + "…"
    }
}
