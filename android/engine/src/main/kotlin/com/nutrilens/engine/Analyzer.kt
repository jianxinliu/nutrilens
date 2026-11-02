package com.nutrilens.engine

import kotlin.math.floor

/**
 * 营养分析引擎：解析结果 → 每100g归一化 / 供能比 / 声称 / 警示 / 每日上限 / 综合判定。
 * 纯 Kotlin，无 Android 依赖。逻辑与 nutriscan/web/js/analysis.js 一致。
 */
object Analyzer {

    private fun r1(v: Double): Double = floor(v * 10.0 + 0.5) / 10.0
    private fun r0(v: Double): Double = floor(v + 0.5)

    /** 数值美化：整数不带小数点，否则保留一位。 */
    private fun fmt(v: Double): String =
        if (v == floor(v)) v.toLong().toString() else r1(v).toString()

    data class Normalized(val per100: Map<String, Double>, val normalizable: Boolean, val reason: String?)

    fun normalizePer100(parsed: ParsedLabel): Normalized {
        val nutrients = parsed.nutrients
        if (parsed.basis == "per100g" || parsed.basis == "per100ml") {
            return Normalized(LinkedHashMap(nutrients), true, null)
        }
        val ss = parsed.servingSize
        if (parsed.basis == "perServing" && ss != null && ss > 0) {
            val p = LinkedHashMap<String, Double>()
            for ((k, v) in nutrients) p[k] = v * 100.0 / ss
            return Normalized(p, true, null)
        }
        return Normalized(
            LinkedHashMap(nutrients), false,
            "营养成分按“每份”标注但未识别每份重量，无法换算成每100g；以下按“每份”数值直接评估。"
        )
    }

    private fun analyzeEnergy(per100: Map<String, Double>): EnergyAnalysis {
        val p = per100["protein"] ?: 0.0
        val f = per100["fat"] ?: 0.0
        val c = per100["carb"] ?: 0.0
        val fib = per100["fiber"] ?: 0.0
        val sug = per100["sugar"] ?: 0.0

        val eP = p * EnergyFactors.PROTEIN
        val eF = f * EnergyFactors.FAT
        val eC = c * EnergyFactors.CARB
        val eFib = fib * EnergyFactors.FIBER
        val computed = eP + eF + eC + eFib
        val labelKJ = per100["energy"]
        val total = if (labelKJ != null && labelKJ > 0) labelKJ else computed

        fun pct(e: Double): Double = if (total > 0) e / total * 100.0 else 0.0

        val ratios = linkedMapOf(
            "protein" to pct(eP),
            "fat" to pct(eF),
            "carb" to pct(eC),
            "sugar" to pct(sug * EnergyFactors.CARB),
            "fiber" to pct(eFib)
        )

        val checks = ArrayList<RatioCheck>()
        fun evalRatio(key: String) {
            val range = ENERGY_RATIO_RANGE[key] ?: return
            if (total <= 0) return
            val v = ratios[key] ?: 0.0
            val ok = v >= range.min && v <= range.max
            var sev = Severity.GOOD
            // 主食类（米饭/馒头/面条）：蛋白、脂肪都很低而碳水很高，碳水供能比高是正常的
            val stapleLike = key == "carb" && v > range.max &&
                (ratios["protein"] ?: 0.0) < 15.0 &&
                (ratios["fat"] ?: 0.0) < 15.0 &&
                (ratios["sugar"] ?: 0.0) < 10.0
            if (!ok && !stapleLike) {
                // 供能比只是结构参考，偏离不代表不能吃（例如坚果、巧克力脂肪供能天然偏高）
                sev = Severity.WARN
            }
            val msg = if (ok || stapleLike) {
                if (stapleLike)
                    "${range.label} ${fmt(r1(v))}%，这是主食/碳水类食物的正常结构（米饭、馒头、面条都这样），不用当成问题。"
                else "${range.label} ${fmt(r1(v))}%，在建议范围 ${fmt(range.min)}–${fmt(range.max)}% 内。"
            } else {
                "${range.label} ${fmt(r1(v))}%，${if (v > range.max) "高于" else "低于"}建议范围 ${fmt(range.min)}–${fmt(range.max)}%。"
            }
            checks.add(RatioCheck(key, range.label, r1(v), range.min, range.max, ok, sev, msg))
        }
        listOf("protein", "fat", "carb", "sugar").forEach { evalRatio(it) }

        return EnergyAnalysis(r0(total), labelKJ?.let { r0(it) }, r0(computed), ratios, checks)
    }

    private fun claimFor(key: String, v: Double?): Claim? {
        if (v == null) return null
        val t = CLAIM_THRESHOLDS[key] ?: return null
        if (t.none != null && v <= t.none) {
            val label = when (key) { "sodium" -> "无钠"; "sugar" -> "无糖"; else -> "不含/极低" }
            return Claim("none", label, Severity.GOOD)
        }
        if (t.low != null && v <= t.low) {
            val label = when (key) { "fat" -> "低脂"; "sugar" -> "低糖"; "sodium" -> "低钠"; else -> "低" }
            return Claim("low", label, Severity.GOOD)
        }
        if (t.high != null && v >= t.high) {
            val label = when (key) {
                "fiber" -> "高纤维"; "protein" -> "高蛋白"
                "sodium" -> "高钠(警示)"; "saturatedFat" -> "饱和脂肪偏高"; else -> "偏高"
            }
            val sev = if (key == "sodium" || key == "saturatedFat") Severity.WARN else Severity.GOOD
            return Claim("high", label, sev)
        }
        return null
    }

    private fun buildWarnings(per100: Map<String, Double>, energy: EnergyAnalysis): List<Advisory> {
        val w = ArrayList<Advisory>()
        fun push(key: String, name: String, msg: String, severity: String, value: Double) {
            w.add(Advisory(key, name, msg, severity, value))
        }

        per100["sodium"]?.let { na ->
            if (na >= 600) push(
                "sodium", "钠",
                "每100g含钠 ${fmt(r0(na))}mg，属高钠食品（≥600mg/100g）；口重的人尤其注意，做菜和零食都要算进去。",
                if (na >= 900) Severity.BAD else Severity.WARN, na
            )
        }
        per100["sugar"]?.let { sug ->
            if (sug >= 22.5) push("sugar", "糖", "每100g含糖 ${fmt(r1(sug))}g，糖含量很高；偶尔吃没问题，平时注意少喝含糖饮料、少吃甜点。", Severity.WARN, sug)
            else if (sug >= 10) push("sugar", "糖", "每100g含糖 ${fmt(r1(sug))}g，糖含量偏高，适量吃。", Severity.WARN, sug)
        }
        per100["saturatedFat"]?.let { sf ->
            if (sf >= 5) push("saturatedFat", "饱和脂肪", "每100g含饱和脂肪 ${fmt(r1(sf))}g，偏高，建议控制。", Severity.WARN, sf)
        }
        per100["transFat"]?.let { tf ->
            if (tf > 0.3) push("transFat", "反式脂肪", "含反式脂肪 ${fmt(r1(tf))}g/100g，应尽量避免（每日<2g）。", Severity.BAD, tf)
            else if (tf > 0) push("transFat", "反式脂肪", "含微量反式脂肪 ${fmt(r1(tf))}g/100g，尽量少吃。", Severity.WARN, tf)
        }
        per100["fat"]?.let { fat ->
            if (fat >= 20) push("fat", "脂肪", "每100g含脂肪 ${fmt(r1(fat))}g，属高脂食品；如果是坚果、巧克力这类天然高脂食物，适量吃是正常的。", Severity.WARN, fat)
        }
        energy.labelKJ?.let { lk ->
            if (lk >= 2000) push(
                "energy", "能量",
                "每100g能量 ${fmt(lk)}kJ（约 ${fmt(r0(lk / 4.184))}kcal），属高能量食品。",
                Severity.WARN, lk
            )
        }
        return w
    }

    private fun buildDailyLimit(per100: Map<String, Double>, parsed: ParsedLabel): DailyLimit {
        val items = ArrayList<DailyLimitItem>()
        data class Consider(val key: String, val adviceKey: String, val value: Double?)
        val considers = listOf(
            Consider("energy", "energy", per100["energy"]),
            Consider("sugar", "sugar", per100["sugar"]),
            Consider("sodium", "sodium", per100["sodium"]),
            Consider("fat", "fat", per100["fat"]),
            Consider("saturatedFat", "satFat", per100["saturatedFat"]),
            Consider("transFat", "transFat", per100["transFat"])
        )
        for (c in considers) {
            val val0 = c.value
            if (val0 == null || val0 <= 0) continue
            val adv = DAILY_ADVICE[c.adviceKey] ?: continue
            val rawMax = adv.limit * 100.0 / val0
            items.add(
                DailyLimitItem(
                    key = c.key,
                    name = NUTRIENTS[c.key]?.name ?: c.key,
                    per100 = r1(val0),
                    unit = if (c.key == "energy") "kJ" else "g",
                    limit = adv.limit,
                    limitUnit = adv.unit,
                    maxGrams = r0(rawMax),
                    advice = adv.text
                )
            )
        }
        items.sortBy { it.maxGrams }

        val servingSize = parsed.servingSize?.takeIf { it > 0 }
        val binding = items.firstOrNull()
        val maxServings = if (binding != null && servingSize != null)
            floor((binding.maxGrams / servingSize) * 10.0) / 10.0 else null

        return DailyLimit(items, binding, servingSize, binding?.maxGrams, maxServings)
    }

    private fun buildVerdict(warnings: List<Advisory>, ratioChecks: List<RatioCheck>, rowsCount: Int): Verdict {
        val bad = warnings.count { it.severity == Severity.BAD } + ratioChecks.count { it.severity == Severity.BAD }
        val warn = warnings.count { it.severity == Severity.WARN } + ratioChecks.count { it.severity == Severity.WARN }
        if (rowsCount == 0) return Verdict("unknown", "无法评估", "未识别到有效营养数据。")
        if (bad > 0) return Verdict("bad", "有需要特别注意的地方", "有 $bad 项指标明显偏高，建议控制频率和份量；偶尔吃一次不用有负担，整体饮食结构更重要。")
        if (warn > 0) return Verdict("warn", "适量就好", "有 $warn 项指标偏高或比例偏离建议，适量吃、注意搭配即可。")
        return Verdict("good", "比较均衡 ✅", "各项指标基本在建议范围内，可以正常吃。")
    }

    private fun buildSuggestions(
        warnings: List<Advisory>,
        ratioChecks: List<RatioCheck>,
        dailyLimit: DailyLimit,
        parsed: ParsedLabel
    ): List<String> {
        val out = ArrayList<String>()
        for (w in warnings) if (w.severity != Severity.GOOD) out.add(w.msg)
        for (c in ratioChecks) if (!c.ok) {
            val extra = when (c.key) {
                "fat" -> "如果经常吃，可以选脂肪更低的同类产品。"
                "sugar" -> "注意控制添加糖摄入。"
                "carb" -> "注意总碳水摄入。"
                else -> ""
            }
            out.add(c.msg + extra)
        }
        val b = dailyLimit.binding
        if (b != null) {
            val sb = StringBuilder()
            sb.append("若以本商品为当天唯一来源，${b.name}一项就把你限制在每天约 ${fmt(b.maxGrams)}g 以内")
            if (dailyLimit.maxServings != null && dailyLimit.servingSize != null) {
                sb.append("（约 ${fmt(dailyLimit.maxServings)} 份，每份 ${fmt(r0(dailyLimit.servingSize))}g）")
            }
            sb.append("。")
            out.add(sb.toString())
        }
        if (out.isEmpty()) out.add("暂无明显风险点，保持均衡饮食即可。")
        out.add("提示：以上基于营养标签与膳食指南估算，不能替代医生或营养师建议。")
        return out
    }

    fun analyze(parsed: ParsedLabel): AnalysisResult {
        val norm = normalizePer100(parsed)
        val per100 = norm.per100
        val energy = analyzeEnergy(per100)

        val nutrientRows = ArrayList<NutrientRow>()
        for ((key, spec) in NUTRIENTS) {
            val v = per100[key] ?: continue
            val claim = claimFor(key, v)
            val nrvPercent = spec.nrv?.let { r1(v / it * 100.0) }
            nutrientRows.add(NutrientRow(key, spec.name, spec.unit, r1(v), nrvPercent, spec.nrv, claim))
        }

        val warnings = buildWarnings(per100, energy)
        val dailyLimit = buildDailyLimit(per100, parsed)
        val verdict = buildVerdict(warnings, energy.checks, nutrientRows.size)
        val suggestions = buildSuggestions(warnings, energy.checks, dailyLimit, parsed)

        val parseWarnings = ArrayList<String>()
        if (!norm.normalizable && norm.reason != null) parseWarnings.add(norm.reason)
        parseWarnings.addAll(parsed.warnings)
        val issues = LabelCheck.check(parsed)
        issues.forEach { parseWarnings.add(it.message) }
        if (nutrientRows.isNotEmpty() && per100["energy"] == null) {
            parseWarnings.add("未读到能量值，供能比按宏量营养素折算，可能有误差。")
        }

        return AnalysisResult(
            ok = nutrientRows.isNotEmpty(),
            basis = parsed.basis,
            basisLabel = parsed.basisLabel,
            servingSize = parsed.servingSize,
            normalizable = norm.normalizable,
            per100 = per100,
            energy = energy,
            nutrientRows = nutrientRows,
            ratioChecks = energy.checks,
            warnings = warnings,
            dailyLimit = dailyLimit,
            verdict = verdict,
            suggestions = suggestions,
            parseWarnings = parseWarnings,
            labelIssues = issues
        )
    }
}
