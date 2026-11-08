package com.nutrilens.app.ai

/**
 * 本会话内已做过的工具/资料动作摘要，注入第 2 条 system 消息，减少重复检索。
 * 不进产品 UI；只给模型看。文本必须确定性，避免拖垮前缀缓存。
 */
class SessionStatus {
    private val searches = linkedSetOf<String>()
    private val fetches = linkedSetOf<String>()
    private val scans = linkedSetOf<String>()
    private val additives = linkedSetOf<String>()
    private val standards = linkedSetOf<String>()
    private val advisorKnowledge = linkedSetOf<String>()
    private val memories = linkedSetOf<String>()
    private val consults = linkedSetOf<String>()
    private val meals = linkedSetOf<String>()
    private val other = linkedSetOf<String>()

    @Synchronized
    fun record(toolName: String, query: String?) {
        val q = query?.trim().orEmpty()
        if (q.isBlank()) return
        when (toolName) {
            "web_search" -> searches += clip(q, 48)
            "fetch_url" -> fetches += clip(q, 64)
            "get_scan" -> scans += clip(q, 40)
            "list_scans" -> scans += "已列扫描"
            "list_meals", "get_day_diet" -> meals += clip(q, 40)
            "lookup_additive" -> additives += clip(q, 24)
            "lookup_standard", "save_standard" -> standards += clip(q, 32)
            "lookup_advisor_knowledge" -> advisorKnowledge += clip(q, 32)
            "list_memories", "save_memory", "update_memory", "delete_memory" ->
                memories += clip("$toolName $q", 40)
            "list_consults", "get_consult" -> consults += clip(q, 40)
            AskQuestions.TOOL_NAME -> other += "已提问用户"
            else -> other += clip("$toolName:$q", 40)
        }
    }

    /** 从本轮已产生的 tool 消息里补记（含本地工具与远程工具）。 */
    @Synchronized
    fun ingest(messages: List<AiMessage>) {
        for (m in messages) {
            if (m.role != "tool") continue
            val name = m.toolName ?: continue
            val q = m.toolQuery?.ifBlank { null } ?: m.content.take(40)
            record(name, q)
        }
    }

    @Synchronized
    fun clear() {
        searches.clear(); fetches.clear(); scans.clear()
        additives.clear(); standards.clear(); advisorKnowledge.clear(); memories.clear()
        consults.clear(); meals.clear(); other.clear()
    }

    /** 给模型看的短状态栏；空则返回空串。 */
    @Synchronized
    fun note(): String {
        val parts = buildList {
            line("已检索", searches)?.let(::add)
            line("已抓取", fetches)?.let(::add)
            line("已读扫描", scans)?.let(::add)
            line("已读饮食", meals)?.let(::add)
            line("已查添加剂", additives)?.let(::add)
            line("已查标准", standards)?.let(::add)
            line("已查顾问知识", advisorKnowledge)?.let(::add)
            line("已用记忆工具", memories)?.let(::add)
            line("已读咨询", consults)?.let(::add)
            line("其它工具", other)?.let(::add)
        }
        if (parts.isEmpty()) return ""
        return buildString {
            appendLine("【本会话已获取】")
            parts.forEach { appendLine("- $it") }
            append("（以上资料本会话已拿到；同一事实不要重复 web_search / get_scan / list_meals，除非用户要更新或换来源。）")
        }
    }

    private fun line(label: String, items: Collection<String>): String? {
        if (items.isEmpty()) return null
        val shown = items.take(4).joinToString("；")
        val more = if (items.size > 4) "…共${items.size}条" else ""
        return "$label：$shown$more"
    }

    private fun clip(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1).trimEnd() + "…"
}
