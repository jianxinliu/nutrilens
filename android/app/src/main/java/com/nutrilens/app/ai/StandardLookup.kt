package com.nutrilens.app.ai

/**
 * 百科页本地搜不到时，让模型联网核对食品标准并返回结构化结果，再写入 custom_standard。
 * 只认公开权威目录与标准原文摘要；限值不确定时写进 pending，不编造。
 */
object StandardLookup {
    const val TIMEOUT_MS = 60_000
    const val MAX_TOKENS = 1600

    val CATEGORIES = listOf(
        "标签与声称", "污染物与限量", "添加剂", "乳制品", "饮料", "粮油", "调味品",
        "肉蛋水产", "果蔬", "坚果零食", "婴幼儿食品", "特殊膳食", "其他"
    )

    val SYSTEM_PROMPT = """
你是中国食品标准资料助手。用户给出标准号或品类/产品名，请核对对应的食品标准并输出结构化 JSON。

要求：
- 只输出严格 JSON，不要解释、不要 Markdown 代码块。
- 结构：{"standards":[{"code":"GB/T 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用于…","key_points":["具体限值或条件"],"grades":"","how_to_pick":"","related":["GB/T 1354"],"sources":["来源说明"],"pending":"不确定的部分"}]}
- code 必须是有效标准号（GB、GB/T、GBZ、NY/T、SB/T、DBS、Q/ 等）；不确定就不要硬造号。
- category 从这些里选一个：${CATEGORIES.joinToString("、")}。
- key_points 写具体限值或条件（如「碎米率 ≤…%」），不要只写「应符合标准要求」。
- 限值没核实就放进 pending，并在 key_points 里标明「公开资料提及…（待核对）」；不要编造数值。
- 优先查官方或权威公开目录（国家标准全文公开系统、食品伙伴网目录、卫健委/市监总局公告）。
- 用户给品类名（如「五常大米」）时，找出最对应的那一条（如 GB/T 19266），最多返回 2 条；找不到返回 {"standards":[]}。
""".trim()

    fun userText(query: String): String =
        "查询：$query\n请核对对应食品标准，输出上面要求的 JSON。"

    data class LookedUpStandard(
        val code: String,
        val year: String,
        val title: String,
        val category: String,
        val kind: String,
        val scope: String,
        val keyPoints: List<String>,
        val grades: String,
        val howToPick: String,
        val related: List<String>,
        val sources: List<String>,
        val pending: String
    )

    fun parse(text: String): List<LookedUpStandard> {
        val root = runCatching { MiniJson.parse(extractJsonObject(text)) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val items = root["standards"] as? List<*> ?: return emptyList()
        return items.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val rawCode = (m["code"] as? String)?.trim().orEmpty()
            if (rawCode.isBlank()) return@mapNotNull null
            // 先归一化再校验，容忍 GBT / GB / T 等写法
            val code = com.nutrilens.engine.FoodStandardLibrary.normalize(rawCode)
            if (!com.nutrilens.engine.FoodStandardLibrary.isValidCode(code)) return@mapNotNull null
            val title = (m["title"] as? String)?.trim().orEmpty()
            val scope = (m["scope"] as? String)?.trim().orEmpty()
            val category = (m["category"] as? String)?.trim().orEmpty()
            if (title.isBlank() || scope.isBlank() || category.isBlank()) return@mapNotNull null
            LookedUpStandard(
                code = code,
                year = (m["year"] as? String)?.trim().orEmpty(),
                title = title,
                category = category,
                kind = (m["kind"] as? String)?.trim()?.ifBlank { "国家标准" } ?: "国家标准",
                scope = scope,
                keyPoints = strList(m["key_points"]),
                grades = (m["grades"] as? String)?.trim().orEmpty(),
                howToPick = (m["how_to_pick"] as? String)?.trim().orEmpty(),
                related = strList(m["related"]),
                sources = strList(m["sources"]),
                pending = (m["pending"] as? String)?.trim().orEmpty()
            )
        }
    }

    private fun strList(v: Any?): List<String> = when (v) {
        is List<*> -> v.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
        is String -> v.split("；", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    private fun extractJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
