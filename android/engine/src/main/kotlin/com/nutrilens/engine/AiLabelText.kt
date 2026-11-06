package com.nutrilens.engine

/**
 * 把视觉大模型读出的结构化标签（营养表逐行、配料原文）转换成标准文本，
 * 再交给 [LabelParser] / [IngredientParser]。这样 AI 识别和本地 OCR 共用同一套解析、单位换算和校验。
 */
object AiLabelText {

    data class Row(val key: String, val name: String, val value: String, val unit: String, val nrv: String)

    /** 营养表行 → 「营养成分表 / 项目 每100g NRV% / 能量 2411kJ 29%」形式的文本。 */
    fun nutritionText(basis: String, rows: List<Row>): String = buildString {
        appendLine("营养成分表")
        appendLine("项目 ${normalizeBasis(basis)} NRV%")
        for (r in rows) {
            val value = cleanNumber(r.value) ?: continue
            val name = NUTRIENTS[r.key]?.name ?: cleanName(r.name)
            if (name.isBlank()) continue
            val unit = normalizeUnit(r.unit)
            val nrv = cleanNumber(r.nrv)?.let { " $it%" } ?: ""
            appendLine("$name $value$unit$nrv")
        }
    }.trimEnd()

    /** 配料原文 → 「配料：……」，原文已带标题时不重复加。 */
    fun ingredientText(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return if (IngredientParser.hasHeader(t)) t else "配料：$t"
    }

    /** 「每100克」「每 100 毫升」「每份(30克)」「Per 100g」→ 解析器认识的写法。 */
    fun normalizeBasis(basis: String): String {
        val b = basis.replace(Regex("\\s+"), "")
        Regex("每份[（(]?(\\d+(?:\\.\\d+)?)(g|克|ml|mL|毫升)").find(b)?.let { m ->
            val u = if (m.groupValues[2].lowercase() in setOf("ml", "毫升")) "mL" else "g"
            return "每份(${m.groupValues[1]}$u)"
        }
        if (b.contains("每份") || b.contains("serving", ignoreCase = true)) return "每份"
        if (Regex("100(ml|毫升)", RegexOption.IGNORE_CASE).containsMatchIn(b)) return "每100mL"
        return "每100g"
    }

    private fun normalizeUnit(u: String): String = when (u.trim().lowercase()) {
        "kj", "千焦" -> "kJ"
        "kcal", "千卡", "大卡" -> "kcal"
        "g", "克" -> "g"
        "mg", "毫克" -> "mg"
        "μg", "µg", "ug", "mcg", "微克" -> "μg"
        else -> u.trim()
    }

    private fun cleanNumber(s: String): String? {
        val m = Regex("([<>≤≥]?)\\s*(\\d[\\d.,]*)").find(s.trim()) ?: return null
        val number = NumericText.normalize(m.groupValues[2]) ?: return null
        return m.groupValues[1] + number
    }

    /** 去掉英文翻译和行首符号：「- 能量 / Energy」→「能量」。 */
    private fun cleanName(s: String): String =
        s.replace(Regex("[/(（].*$"), "")
            .replace(Regex("[A-Za-z].*$"), "")
            .trim(' ', '-', '—', '·', '•', '\t')
}
