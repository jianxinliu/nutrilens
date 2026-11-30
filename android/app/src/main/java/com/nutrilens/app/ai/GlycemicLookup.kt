package com.nutrilens.app.ai

import com.nutrilens.engine.GlycemicIndex

/**
 * 升糖指数页本地表查不到时，让模型联网核对 GI 并返回结构化结果，再写入 custom_gi。
 *
 * 只认公开权威来源（《中国食物成分表》GI 附表、中国营养学会/卫健委、国际 GI 表）；
 * 没有可靠来源就返回找不到，不用推测值填表。
 */
object GlycemicLookup {
    const val TIMEOUT_MS = 60_000
    const val MAX_TOKENS = 900

    val SYSTEM_PROMPT = """
你是食物升糖指数资料助手。用户给出一种食物名，请核对它的血糖生成指数（GI）并输出结构化 JSON。

要求：
- 只输出严格 JSON，不要解释、不要 Markdown 代码块。
- 结构：{"found":true,"name":"食物名","category":"品类","gi":72,"note":"做法/品种差异","source":"出处"}
- category 从这些里选一个：${GlycemicIndex.categories.joinToString("、")}。
- gi 用 0–110 之间的数值。GI 分级：低 0<GI≤55、中 55<GI≤70、高 GI>70。
- source 写具体出处（如「中国食物成分表（标准版）GI 附表」「中国营养学会 T/CNSS 018—2023」）；没有出处就不要返回 found:true。
- 同种食物因做法/品种差异很大时，取最常见的做法，并在 note 里写清（如「煮」或「烤」）。
- 只能引用你能核对到的公开资料；查不到或数值不确定时返回 {"found":false}，不要猜测。
- 不评价某食物「健康/不健康」，只给 GI 参考值。
""".trim()

    fun userText(query: String): String =
        "查询：${query.trim()}\n请核对它的 GI，输出上面要求的 JSON。"

    data class LookedUpGi(
        val name: String,
        val category: String,
        val gi: Double,
        val note: String,
        val source: String
    )

    /** 解析模型输出；品类不在内置列表时落到「其他」，缺名称/数值/来源直接丢弃。 */
    fun parse(text: String): LookedUpGi? {
        val root = runCatching { MiniJson.parse(extractJsonObject(text)) }.getOrNull() as? Map<*, *> ?: return null
        val found = root["found"] as? Boolean ?: (root["gi"] != null)
        if (!found) return null
        val name = (root["name"] as? String)?.trim().orEmpty()
        if (name.isBlank()) return null
        val gi = when (val raw = root["gi"]) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull() ?: return null
            else -> return null
        }
        if (gi <= 0.0 || gi > 110.0) return null
        val source = (root["source"] as? String)?.trim().orEmpty()
        if (source.isBlank()) return null
        val rawCategory = (root["category"] as? String)?.trim().orEmpty()
        val category = rawCategory.takeIf { it in GlycemicIndex.categories } ?: GlycemicIndex.CATEGORY_OTHER
        return LookedUpGi(
            name = name,
            category = category,
            gi = gi,
            note = (root["note"] as? String)?.trim().orEmpty(),
            source = source
        )
    }

    private fun extractJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
