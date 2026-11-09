package com.nutrilens.engine

/**
 * 咨询顾问本地知识库：饮食流派、健康生活方式、《中国居民膳食指南》等公开要点。
 *
 * 设计目标：模型回答这些话题时先查本地条目，再决定是否联网；条目带出处与证据强弱，
 * 避免只靠提示词自称「全能」。内容为面向消费者的摘要，不是标准全文，也不做疾病诊断。
 */
enum class AdvisorTopicKind {
    /** 饮食流派 / 模式。 */
    DIET_SCHOOL,
    /** 睡眠、运动、压力、饮水、节律、习惯等。 */
    LIFESTYLE,
    /** 公开膳食指南 / 权威建议摘录。 */
    GUIDELINE,
    /** 高频实操问答（早餐、外卖、代餐等）。 */
    FAQ
}

data class AdvisorKnowledgeEntry(
    val id: String,
    val kind: AdvisorTopicKind,
    /** 展示名。 */
    val title: String,
    /** 检索别名与常见叫法。 */
    val aliases: List<String> = emptyList(),
    /** 一句话结论。 */
    val summary: String,
    /** 原理 / 核心做法，2–5 条。 */
    val principles: List<String> = emptyList(),
    /** 更适合谁。 */
    val whoFits: List<String> = emptyList(),
    /** 风险、不适用或需谨慎之处。 */
    val risks: List<String> = emptyList(),
    /** 可执行落地建议。 */
    val howToPractice: List<String> = emptyList(),
    /** 证据强弱与口径说明（中性）。 */
    val evidence: String = "",
    /** 公开出处，便于模型写 sources / 用户核对。 */
    val sources: List<String> = emptyList(),
    /** 相关条目 id。 */
    val related: List<String> = emptyList()
)

object AdvisorKnowledgeLibrary {

    val all: List<AdvisorKnowledgeEntry> = AdvisorKnowledgeData.all

    fun byId(id: String): AdvisorKnowledgeEntry? =
        all.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }

    fun byKind(kind: AdvisorTopicKind): List<AdvisorKnowledgeEntry> =
        all.filter { it.kind == kind }

    /**
     * 关键词检索：标题 / 别名 / 摘要 / 原理命中；同分时流派与指南略优先于生活方式细节。
     */
    fun search(query: String, limit: Int = 3): List<AdvisorKnowledgeEntry> {
        val q = query.trim()
        if (q.isEmpty()) return all.take(limit)
        val tokens = tokenize(q)
        return all.map { e -> e to score(e, q, tokens) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AdvisorKnowledgeEntry, Int>> { it.second }.thenBy { it.first.id })
            .take(limit.coerceAtLeast(1))
            .map { it.first }
    }

    /** 给系统提示注入的短目录，提醒模型有哪些本地条目可查。 */
    fun catalogDigest(maxChars: Int = 1000): String {
        fun titles(kind: AdvisorTopicKind) =
            byKind(kind).joinToString("、") { it.title }
        val body = buildString {
            append("饮食流派：").append(titles(AdvisorTopicKind.DIET_SCHOOL)).append('。')
            append("生活方式：").append(titles(AdvisorTopicKind.LIFESTYLE)).append('。')
            append("指南要点：").append(titles(AdvisorTopicKind.GUIDELINE)).append('。')
            append("常见问答：").append(titles(AdvisorTopicKind.FAQ)).append('。')
            append("涉及以上话题时，先用 lookup_advisor_knowledge 查本地条目再回答；本地没有或要最新数值再联网。")
        }
        return if (body.length <= maxChars) body else body.take(maxChars - 1).trimEnd() + "…"
    }

    /** 工具返回给模型的可读文本。 */
    fun format(entry: AdvisorKnowledgeEntry): String = buildString {
        appendLine("${entry.title}（${kindLabel(entry.kind)}，id=${entry.id}）")
        appendLine("结论：${entry.summary}")
        if (entry.principles.isNotEmpty()) appendLine("原理/要点：${entry.principles.joinToString("；")}")
        if (entry.whoFits.isNotEmpty()) appendLine("更适合：${entry.whoFits.joinToString("；")}")
        if (entry.risks.isNotEmpty()) appendLine("风险/谨慎：${entry.risks.joinToString("；")}")
        if (entry.howToPractice.isNotEmpty()) appendLine("怎么做：${entry.howToPractice.joinToString("；")}")
        if (entry.evidence.isNotBlank()) appendLine("证据口径：${entry.evidence}")
        if (entry.related.isNotEmpty()) appendLine("相关条目：${entry.related.joinToString("、")}")
        if (entry.sources.isNotEmpty()) append("依据：${entry.sources.joinToString("；")}")
    }.trim()

    fun formatHits(hits: List<AdvisorKnowledgeEntry>): String =
        if (hits.isEmpty()) ""
        else hits.joinToString("\n\n") { format(it) }

    private fun kindLabel(kind: AdvisorTopicKind): String = when (kind) {
        AdvisorTopicKind.DIET_SCHOOL -> "饮食流派"
        AdvisorTopicKind.LIFESTYLE -> "生活方式"
        AdvisorTopicKind.GUIDELINE -> "指南要点"
        AdvisorTopicKind.FAQ -> "常见问答"
    }

    private fun tokenize(q: String): List<String> {
        val parts = q.lowercase()
            .split(Regex("[\\s,，、/|；;]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
        return (parts + q.trim()).distinct()
    }

    private fun score(e: AdvisorKnowledgeEntry, raw: String, tokens: List<String>): Int {
        var s = 0
        val title = e.title
        if (title.equals(raw, ignoreCase = true)) s += 120
        if (title.contains(raw, ignoreCase = true) || raw.contains(title, ignoreCase = true)) s += 90
        for (a in e.aliases) {
            if (a.equals(raw, ignoreCase = true)) s += 110
            else if (a.contains(raw, ignoreCase = true) || raw.contains(a, ignoreCase = true)) s += 80
        }
        for (t in tokens) {
            if (title.contains(t, ignoreCase = true)) s += 40
            if (e.aliases.any { it.contains(t, ignoreCase = true) }) s += 35
            if (e.summary.contains(t, ignoreCase = true)) s += 12
            if (e.principles.any { it.contains(t, ignoreCase = true) }) s += 8
            if (e.howToPractice.any { it.contains(t, ignoreCase = true) }) s += 6
        }
        if (s == 0) return 0
        // 轻微微偏置，避免生活方式噪音压过流派/指南
        s += when (e.kind) {
            AdvisorTopicKind.GUIDELINE -> 3
            AdvisorTopicKind.DIET_SCHOOL -> 2
            AdvisorTopicKind.FAQ -> 1
            AdvisorTopicKind.LIFESTYLE -> 0
        }
        return s
    }
}
