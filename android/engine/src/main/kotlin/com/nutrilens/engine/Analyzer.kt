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
            // 供能比只作结构参考：偏离不代表"不能吃"（坚果、巧克力、主食的供能结构天然如此），
            // 因此这里不再给出 WARN/BAD，真正的好坏由绝对含量与食材性质决定。
            if (!ok && !stapleLike) sev = Severity.GOOD
            val msg = if (ok || stapleLike) {
                if (stapleLike)
                    "${range.label} ${fmt(r1(v))}%，这是主食/碳水类食物的正常结构（米饭、馒头、面条都这样），不用当成问题。"
                else "${range.label} ${fmt(r1(v))}%，在建议范围 ${fmt(range.min)}–${fmt(range.max)}% 内。"
            } else {
                "${range.label} ${fmt(r1(v))}%，${if (v > range.max) "高于" else "低于"}常见参考范围 ${fmt(range.min)}–${fmt(range.max)}%；供能比只说明结构，不单独作为好坏判断。"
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

    // 天然食材识别：避免把坚果、乳制品、可可、纯肉这类整食当成"高脂高能量的问题食品"。
    private val NATURAL_HINTS: Map<String, List<String>> = linkedMapOf(
        "坚果籽类" to listOf("坚果","巴旦木","杏仁","核桃","腰果","榛子","花生","开心果","松子","芝麻","瓜子","奇亚籽","亚麻籽"),
        "乳制品" to listOf("生牛乳","牛乳","牛奶","乳粉","奶粉","奶酪","芝士","酸奶","稀奶油"),
        "可可制品" to listOf("可可液块","可可脂","可可粉","可可膏","黑巧克力"),
        "蛋类" to listOf("鸡蛋","蛋黄","蛋清"),
        "肉蛋水产" to listOf("猪肉","牛肉","鸡肉","羊肉","鱼肉","虾","三文鱼","金枪鱼"),
        "豆类" to listOf("大豆","黄豆","黑豆","鹰嘴豆","豌豆","扁豆"),
        "谷物薯类" to listOf("小麦粉","大米","糙米","燕麦","玉米","荞麦","藜麦","红薯","紫薯","马铃薯"),
        "果蔬" to listOf("苹果","香蕉","草莓","蓝莓","番茄","胡萝卜","菠菜","橙")
    )

    private fun naturalFoods(parsed: ParsedLabel): Set<String> {
        val text = parsed.rawText
        if (text.isBlank()) return emptySet()
        val out = LinkedHashSet<String>()
        for ((tag, words) in NATURAL_HINTS) if (words.any { text.contains(it) }) out.add(tag)
        return out
    }

    private fun hasAddedFatBlend(parsed: ParsedLabel): Boolean =
        listOf("植脂末","代可可脂","起酥油","人造奶油","氢化").any { parsed.rawText.contains(it) }

    private fun buildWarnings(
        per100: Map<String, Double>,
        energy: EnergyAnalysis,
        natural: Set<String>,
        blend: Boolean
    ): List<Advisory> {
        val w = ArrayList<Advisory>()
        fun push(key: String, name: String, msg: String, severity: String, value: Double) {
            w.add(Advisory(key, name, msg, severity, value))
        }

        val naturalText = if (natural.isEmpty()) "" else "（${natural.joinToString("、")}属于天然食材，这类成分高是正常的）"

        per100["sodium"]?.let { na ->
            if (na >= 1000) push(
                "sodium", "钠",
                "每100g含钠 ${fmt(r0(na))}mg，盐分很高；平时做菜和零食都要算进去，吃的时候注意份量。",
                Severity.BAD, na
            ) else if (na >= 600) push(
                "sodium", "钠",
                "每100g含钠 ${fmt(r0(na))}mg，偏高；口重的人尤其注意，适量吃、别同时搭配其他咸味食物。",
                Severity.WARN, na
            )
        }
        per100["sugar"]?.let { sug ->
            if (sug >= 22.5) push(
                "sugar", "糖",
                "每100g含糖 ${fmt(r1(sug))}g，含糖量高；偶尔吃没问题，平时注意少喝含糖饮料、少吃甜点。",
                Severity.WARN, sug
            ) else if (sug >= 10) push(
                "sugar", "糖",
                "每100g含糖 ${fmt(r1(sug))}g，有一定糖分；如果是乳制品或水果里的天然糖，不用太紧张，注意总摄入即可。",
                Severity.INFO, sug
            )
        }
        per100["saturatedFat"]?.let { sf ->
            if (sf >= 5) push(
                "saturatedFat", "饱和脂肪",
                if (natural.isNotEmpty())
                    "每100g含饱和脂肪 ${fmt(r1(sf))}g$naturalText，适量吃没问题；如果当天还吃了其他高脂食物，注意总量。"
                else "每100g含饱和脂肪 ${fmt(r1(sf))}g，偏高；可参考膳食指南把饱和脂肪控制在总能量的 10% 以内。",
                if (natural.isNotEmpty()) Severity.INFO else Severity.WARN, sf
            )
        }
        per100["transFat"]?.let { tf ->
            if (tf > 0.3) push("transFat", "反式脂肪", "含反式脂肪 ${fmt(r1(tf))}g/100g，这类成分对心血管不利，建议尽量少吃（每日<2g）。", Severity.BAD, tf)
            else if (tf > 0) push("transFat", "反式脂肪", "含微量反式脂肪 ${fmt(r1(tf))}g/100g，少量吃问题不大，别长期大量吃。", Severity.INFO, tf)
        }
        per100["fat"]?.let { fat ->
            if (fat >= 20) push(
                "fat", "脂肪",
                if (blend) "每100g含脂肪 ${fmt(r1(fat))}g，且配料里有植脂末/代可可脂/起酥油这类加工油脂，注意频率和份量。"
                else if (natural.isNotEmpty()) "每100g含脂肪 ${fmt(r1(fat))}g$naturalText，适量吃是正常的。"
                else "每100g含脂肪 ${fmt(r1(fat))}g，偏高；注意份量，搭配蔬菜和全谷物。",
                if (blend) Severity.WARN else Severity.INFO, fat
            )
        }
        energy.labelKJ?.let { lk ->
            if (lk >= 2000) push(
                "energy", "能量",
                "每100g能量 ${fmt(lk)}kJ（约 ${fmt(r0(lk / 4.184))}kcal）；能量密度高，注意一次吃多少。",
                Severity.INFO, lk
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

    /**
     * GB 28050 对预包装食品强制标示的营养素（业内称「1+4」）。
     * 缺项过多时剩余数据不足以支撑健康结论，只能说明信息不完整。
     */
    private val CORE_NUTRIENTS: List<Pair<String, String>> = listOf(
        "energy" to "能量",
        "protein" to "蛋白质",
        "fat" to "脂肪",
        "carb" to "碳水化合物",
        "sodium" to "钠"
    )

    /** 返回强制标示项中未解析到数值的项目名称，保持 GB 28050 的列出顺序。 */
    fun missingCoreNutrients(per100: Map<String, Double>): List<String> =
        CORE_NUTRIENTS.filter { per100[it.first] == null }.map { it.second }

    private fun buildVerdict(
        warnings: List<Advisory>,
        ratioChecks: List<RatioCheck>,
        rowsCount: Int,
        missingCore: List<String>
    ): Verdict {
        // 判定只看绝对含量与食材性质，不看供能比：供能比高的天然食物（坚果、可可、主食）不该被判为"不健康"。
        val bad = warnings.count { it.severity == Severity.BAD }
        val warns = warnings.filter { it.severity == Severity.WARN }
        if (rowsCount == 0) {
            return Verdict("unknown", "无法评估", "未识别到有效营养数据。", missingCore = missingCore)
        }
        // 强制标示项缺 2 项及以上：不给健康结论，避免只用个别指标就下「比较均衡」的判断。
        if (missingCore.size >= 2) {
            val read = CORE_NUTRIENTS.size - missingCore.size
            return Verdict(
                "unknown", "信息不完整",
                "营养成分表缺少${missingCore.joinToString("、")}，GB 28050 强制标示的能量、蛋白质、脂肪、碳水化合物、钠只读到 $read 项，无法判断整体是否均衡。标签可能没读全，建议重拍或手动输入。",
                missingCore = missingCore
            )
        }
        // 只缺 1 项：仍按现有规则给结论，但标明基于部分数据。
        val partial = missingCore.size == 1
        val partialNote = if (partial) "（基于部分数据：未读到${missingCore.first()}，结论仅供参考。）" else ""
        if (bad > 0) return Verdict(
            "bad", "有需要特别注意的地方",
            "有 $bad 项指标确实偏高，注意频率和份量就好；偶尔吃一次不用有负担，整体饮食结构更重要。$partialNote",
            missingCore, partial
        )
        if (warns.size >= 2) return Verdict(
            "warn", "适量就好",
            "有 ${warns.size} 项（${warns.joinToString("、") { it.name }}）偏高，适量吃、注意搭配即可。$partialNote",
            missingCore, partial
        )
        if (warns.size == 1) return Verdict(
            "warn", "大体可以",
            "只有${warns.first().name}一项偏高，平时适量吃没问题，不用因此忌口。$partialNote",
            missingCore, partial
        )
        return Verdict(
            "good", "比较均衡 ✅",
            "各项指标没有明显问题，可以正常吃。$partialNote",
            missingCore, partial
        )
    }

    private fun buildSuggestions(
        warnings: List<Advisory>,
        ratioChecks: List<RatioCheck>,
        dailyLimit: DailyLimit,
        parsed: ParsedLabel
    ): List<String> {
        val out = ArrayList<String>()
        for (w in warnings) if (w.severity != Severity.GOOD) out.add(w.msg)
        for (c in ratioChecks) if (c.severity != Severity.GOOD) {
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
        if (out.isEmpty()) out.add("没有发现需要特别留意的点，按平时的量吃就好。")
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

        val natural = naturalFoods(parsed)
        val warnings = buildWarnings(per100, energy, natural, hasAddedFatBlend(parsed))
        val dailyLimit = buildDailyLimit(per100, parsed)
        val missingCore = missingCoreNutrients(per100)
        val verdict = buildVerdict(warnings, energy.checks, nutrientRows.size, missingCore)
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
