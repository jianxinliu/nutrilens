package com.nutrilens.engine

/**
 * 营养成分表解析：把 OCR 原始文本 → 结构化 ParsedLabel。
 * 纯 Kotlin，无 Android 依赖。逻辑与 nutriscan/web/js/parse.js 一致。
 */
object LabelParser {

    /**
     * 匹配顺序：名字是别的营养素前缀/子串的放后面，
     * 如「单不饱和脂肪酸」先于「饱和脂肪」，「维生素B12」先于「维生素B1」。
     */
    private val MATCH_PRIORITY: List<String> = run {
        val first = listOf(
            "monoUnsatFat", "polyUnsatFat", "saturatedFat", "transFat", "sugar", "fiber", "cholesterol",
            "protein", "fat", "carb", "energy", "vitaminB12"
        )
        first + NUTRIENT_KEYS.filter { it !in first }
    }

    private fun normalizeText(raw: String?): String {
        if (raw == null) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val c = when {
                ch in '\uFF10'..'\uFF19' -> (ch.code - 0xFEE0).toChar() // 全角数字
                ch == '\uFF0E' || ch == '\u3002' -> '.'                  // 全角句点/中文句号
                ch == '\uFF0C' -> ','                                   // 全角逗号
                ch == '：' -> ':'
                ch == '（' -> '('
                ch == '）' -> ')'
                ch == '％' -> '%'
                ch == '\u00A0' -> ' '
                else -> ch
            }
            sb.append(c)
        }
        return fixOcrConfusions(sb.toString())
    }

    /**
     * 短拉丁别名（k / ca / fe / zn）必须自成词。
     *
     * 否则「维生素K 25μg」会先被钾的别名 k 命中，把 25μg 换算成钾 0.025mg，
     * 真正的维生素 K 行反而读不到。判定：前一个字符不能是字母或数字，
     * 后一个字符不能是拉丁字母（避免把「kcal」「cafe」这类词内部当成别名）。
     */
    private fun isStandaloneShortAlias(line: String, idx: Int, alias: String): Boolean {
        if (alias.length > 2 || alias.any { it.code > 127 }) return true
        val before = line.getOrNull(idx - 1)
        if (before != null && before.isLetterOrDigit()) return false
        val after = line.getOrNull(idx + alias.length)
        if (after != null && after.code < 128 && after.isLetter()) return false
        return true
    }

    /** OCR 常见形近字误识（如「千焦」→「干焦」、「毫克」→「亳克」），在解析前纠正。 */
    private val OCR_CONFUSIONS = listOf(
        Regex("(\\d\\s*)[干于千午]\\s*[焦集]") to "$1千焦",
        Regex("(\\d\\s*)[干于]\\s*卡") to "$1千卡",
        Regex("(\\d\\s*)[亳毛]\\s*克") to "$1毫克",
        Regex("(\\d\\s*)[徽傲]\\s*克") to "$1微克"
    )

    private fun fixOcrConfusions(s: String): String =
        OCR_CONFUSIONS.fold(s) { acc, (re, rep) -> re.replace(acc, rep) }

    private fun cleanNumber(numStr: String): Double? = NumericText.normalize(numStr)?.toDoubleOrNull()

    private data class BasisInfo(val basis: String, val basisLabel: String, val servingSize: Double?, val servingUnit: String)

    private fun parseBasis(text: String): BasisInfo {
        val t = text.replace(Regex("\\s+"), "")
        Regex("serving\\s*size[:\\s]*(\\d+(?:\\.\\d+)?)\\s*(g|克|ml|毫升)?", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            return BasisInfo("perServing", "每份", m.groupValues[1].toDoubleOrNull(), m.groupValues[2].ifEmpty { "g" })
        }
        Regex("每份[（(]?\\s*(\\d+(?:\\.\\d+)?)\\s*(g|克|ml|毫升)?", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            return BasisInfo("perServing", "每份", m.groupValues[1].toDoubleOrNull(), m.groupValues[2].ifEmpty { "g" })
        }
        if (Regex("每份|per\\s*serving", RegexOption.IGNORE_CASE).containsMatchIn(t)) return BasisInfo("perServing", "每份", null, "g")
        if (Regex("每\\s*100\\s*(ml|毫升)", RegexOption.IGNORE_CASE).containsMatchIn(t)) return BasisInfo("per100ml", "每100mL", null, "ml")
        if (Regex("每\\s*100\\s*(g|克)", RegexOption.IGNORE_CASE).containsMatchIn(t)) return BasisInfo("per100g", "每100g", null, "g")
        Regex("per\\s*100\\s*(g|ml)", RegexOption.IGNORE_CASE).find(t)?.let { m ->
            val u = m.groupValues[1]
            val isMl = u.equals("ml", true)
            return BasisInfo(if (isMl) "per100ml" else "per100g", "每100$u", null, u)
        }
        return BasisInfo("unknown", "未标注（默认按每100g处理）", null, "g")
    }

    private data class FoundValue(val value: Double, val unit: String, val cmp: String, val rest: String, val raw: String)

    private fun findValueWithUnit(s: String): FoundValue? {
        val re = Regex(
            "([<>≤≥]?)\\s*(\\d+(?:[.,]\\d+)?)\\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)?\\s*(?:\\(\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*\\))?",
            RegexOption.IGNORE_CASE
        )
        val m = re.find(s) ?: return null
        val cmp = m.groupValues[1]
        val num = cleanNumber(m.groupValues[2]) ?: return null
        val unit = m.groupValues[3].lowercase()
        val rest = s.substring(m.range.last + 1)
        return FoundValue(num, unit, cmp, rest, m.value)
    }

    /** 判断某行是否「只是一个带单位的数值」（如 “600毫克”），用于名称与数值被拆到相邻两行的兜底。 */
    private fun isUnitValueLine(s: String): Boolean {
        if (s.isBlank()) return false
        val re = Regex(
            "^\\s*[<>≤≥]?\\s*\\d+(?:[.,]\\d+)?\\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)\\s*(?:\\(\\s*\\d+(?:\\.\\d+)?\\s*%\\s*\\)|\\d+(?:\\.\\d+)?\\s*%)?\\s*$",
            RegexOption.IGNORE_CASE
        )
        return re.matches(s)
    }

    private data class Conv(val value: Double, val unit: String, val assumed: Boolean, val converted: Boolean)

    private fun convertUnit(key: String, value: Double, unit: String): Conv {
        val spec = NUTRIENTS[key]!!
        val target = spec.unit
        if (unit.isEmpty()) return Conv(value, target, true, false)
        val u = unit.lowercase()
        val massToMg = mapOf("g" to 1000.0, "克" to 1000.0, "mg" to 1.0, "毫克" to 1.0, "μg" to 0.001, "ug" to 0.001, "mcg" to 0.001, "微克" to 0.001)
        val massToG = mapOf("g" to 1.0, "克" to 1.0, "mg" to 0.001, "毫克" to 0.001, "μg" to 0.000001, "ug" to 0.000001, "mcg" to 0.000001, "微克" to 0.000001)

        if (key == "energy") {
            if (u == "kj" || u == "千焦") return Conv(value, "kJ", false, false)
            if (u == "kcal" || u == "千卡" || u == "大卡") return Conv(value * 4.184, "kJ", false, true)
            return Conv(value, target, true, false)
        }
        if (target == "mg") {
            massToMg[u]?.let { return Conv(value * it, "mg", false, !(u == "mg" || u == "毫克")) }
            return Conv(value, target, true, false)
        }
        if (target == "g") {
            massToG[u]?.let { return Conv(value * it, "g", false, !(u == "g" || u == "克")) }
            return Conv(value, target, true, false)
        }
        if (target.contains("μg")) {
            if (u == "μg" || u == "ug" || u == "mcg" || u == "微克") return Conv(value, target, false, false)
            if (u == "mg" || u == "毫克") return Conv(value * 1000.0, target, false, true)
            massToG[u]?.let { return Conv(value * it * 1e6, target, false, true) }
            return Conv(value, target, true, false)
        }
        return Conv(value, target, true, false)
    }

    fun parse(rawText: String?): ParsedLabel {
        val safeRaw = rawText ?: ""
        val text = normalizeText(safeRaw)
        val warnings = ArrayList<String>()
        val basisInfo = parseBasis(text)
        if (basisInfo.basis == "unknown") {
            warnings.add("未识别到计量基准（每100g/每份），已默认按“每100g”估算，请核对。")
        }

        val lines = text.split(Regex("[\\n\\r]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val assigned = LinkedHashMap<String, ParsedRow>()

        fun tryLine(line: String, lineIdx: Int): Boolean {
            for (key in MATCH_PRIORITY) {
                if (assigned.containsKey(key)) continue
                val spec = NUTRIENTS[key]!!
                for (alias in spec.aliases) {
                    if (key == "fat" && Regex("饱和|反式").containsMatchIn(line)) continue
                    if (key == "saturatedFat" && line.contains("不饱和")) continue
                    if (key == "vitaminB1" && Regex("(?i)b1[0-9２]").containsMatchIn(line)) continue
                    if (key == "carb" && line.contains("糖") && !line.contains("碳水")) continue
                    val idx = line.indexOf(alias, ignoreCase = true)
                    if (idx == -1) continue
                    if (!isStandaloneShortAlias(line, idx, alias)) continue
                    val after = line.substring(idx + alias.length)
                    var found = findValueWithUnit(after)
                    var nrvText = after
                    // 邻行兜底：本行只有名称、没有数值，但相邻行是「纯数值+单位」（表格单元格被拆行）
                    if (found == null) {
                        val cands = listOfNotNull(lines.getOrNull(lineIdx - 1), lines.getOrNull(lineIdx + 1))
                        for (cand in cands) {
                            if (isUnitValueLine(cand)) {
                                val f = findValueWithUnit(cand)
                                if (f != null) { found = f; nrvText = cand; break }
                            }
                        }
                    }
                    val fv = found ?: continue
                    var nrvPercent: Double? = null
                    val paren = Regex("\\(\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*\\)").find(nrvText)
                    if (paren != null) nrvPercent = paren.groupValues[1].toDoubleOrNull()
                    else {
                        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*%").find(fv.rest)
                        if (pct != null) nrvPercent = pct.groupValues[1].toDoubleOrNull()
                    }
                    val conv = convertUnit(key, fv.value, fv.unit)
                    assigned[key] = ParsedRow(
                        key = key, name = spec.name, value = conv.value,
                        unit = conv.unit, rawValue = fv.value, rawUnit = fv.unit,
                        cmp = fv.cmp, nrvPercent = nrvPercent, raw = line,
                        assumedUnit = conv.assumed, converted = conv.converted
                    )
                    return true
                }
            }
            return false
        }

        for (i in lines.indices) tryLine(lines[i], i)

        // 整段兜底：一行可能含多个营养素，或 OCR 丢失换行
        if (!assigned.containsKey("energy") || assigned.size < 3) {
            for (key in MATCH_PRIORITY) {
                if (assigned.containsKey(key)) continue
                val spec = NUTRIENTS[key]!!
                for (alias in spec.aliases) {
                    val idx = text.indexOf(alias, ignoreCase = true)
                    if (idx == -1) continue
                    val start = idx + alias.length
                    val end = (start + 20).coerceAtMost(text.length)
                    val after = text.substring(start, end)
                    val found = findValueWithUnit(after) ?: continue
                    val conv = convertUnit(key, found.value, found.unit)
                    val pctMatch = Regex("\\(\\s*(\\d+(?:\\.\\d+)?)\\s*%\\s*\\)").find(after)
                        ?: Regex("(\\d+(?:\\.\\d+)?)\\s*%").find(after)
                    assigned[key] = ParsedRow(
                        key = key, name = spec.name, value = conv.value,
                        unit = conv.unit, rawValue = found.value, rawUnit = found.unit,
                        cmp = found.cmp, nrvPercent = pctMatch?.groupValues?.get(1)?.toDoubleOrNull(),
                        raw = alias + after.take(16), assumedUnit = conv.assumed,
                        converted = conv.converted, fromFallback = true
                    )
                    break
                }
            }
        }

        val rows = ArrayList<ParsedRow>()
        for (key in NUTRIENT_KEYS) assigned[key]?.let { rows.add(it) }

        if (rows.isEmpty()) warnings.add("未解析出任何营养素，请确认图片清晰或改用手动录入。")
        assigned["energy"]?.let { if (it.assumedUnit) warnings.add("能量的单位未识别，已按 kJ 处理，请核对（若为 kcal 数值会偏小）。") }

        val nutrients = LinkedHashMap<String, Double>()
        for (key in NUTRIENT_KEYS) assigned[key]?.let { nutrients[key] = it.value }

        return ParsedLabel(
            ok = rows.isNotEmpty(),
            basis = basisInfo.basis,
            basisLabel = basisInfo.basisLabel,
            servingSize = basisInfo.servingSize,
            servingUnit = basisInfo.servingUnit,
            nutrients = nutrients,
            rows = rows,
            warnings = warnings,
            rawText = safeRaw
        )
    }

    /**
     * OCR 候选排序用的「可信营养素个数」：识别到的个数减去明显不合理的值。
     * 多栏包装按列重组时，数值常错配到别的营养素上（能量=8、碳水=2411、钠=8500），
     * 只数个数会让这种候选胜出。分值尺度与个数一致（引擎里的阈值 5/6/8 仍然适用）。
     */
    fun plausibilityScore(p: ParsedLabel): Int {
        val n = p.nutrients
        if (n.isEmpty()) return 0
        val perServing = p.basis == "perServing"
        var bad = 0
        for ((key, v) in n) {
            val unit = NUTRIENTS[key]?.unit ?: continue
            val implausible = when {
                v < 0 -> true
                key == "energy" -> v > 4000 && !perServing
                key == "sodium" -> v > 40_000
                unit == "g" -> v > 100 && !perServing
                unit == "mg" -> v > 100_000
                else -> false
            }
            if (implausible) bad++
        }
        if (!perServing) {
            val macro = listOf("protein", "fat", "carb").sumOf { n[it] ?: 0.0 }
            if (macro > 105) bad++
            val e = n["energy"]
            val pr = n["protein"]; val f = n["fat"]; val c = n["carb"]
            // GB 28050 能量系数：蛋白质/碳水 17 kJ/g、脂肪 37 kJ/g；三大营养素齐全时才校验能量
            if (e != null && pr != null && f != null && c != null) {
                val calc = 17 * pr + 37 * f + 17 * c
                if (calc > 50 && (e < 0.5 * calc || e > 1.6 * calc)) bad += 2
            }
        }
        return (n.size - 2 * bad).coerceAtLeast(0)
    }

    /** 便捷：直接解析文本。 */
    fun parseNutritionLabel(rawText: String?): ParsedLabel = parse(rawText)
}
