package com.nutrilens.engine

/**
 * 营养标签的内部一致性校验，用来发现识别错误（串行、错位、小数点丢失、单位错）。
 *
 * - 能量与宏量营养素折算值是否吻合（GB 28050 折算系数：蛋白质/碳水 17、脂肪 37、膳食纤维 8 kJ/g）；
 * - 子项不应大于母项：饱和/反式/单不饱和/多不饱和脂肪 ≤ 脂肪，糖 ≤ 碳水化合物；
 * - 每 100g 中蛋白质 + 脂肪 + 碳水 不应超过 100g；
 * - 印刷的 NRV% 与数值是否对得上。
 *
 * severe = 几乎可以肯定读错了（用于触发 AI 重新核对）；否则只作提示。
 */
object LabelCheck {

    data class Issue(val severe: Boolean, val message: String)

    fun check(parsed: ParsedLabel): List<Issue> {
        if (!parsed.ok) return emptyList()
        val out = ArrayList<Issue>()
        val n = parsed.nutrients
        val p = n["protein"]; val f = n["fat"]; val c = n["carb"]
        val fib = n["fiber"] ?: 0.0
        val e = n["energy"]

        // 1) 能量 vs 宏量营养素（同一计量基准下比较，不必换算到每100g）
        if (e != null && p != null && f != null && c != null) {
            val computed = p * EnergyFactors.PROTEIN + f * EnergyFactors.FAT + c * EnergyFactors.CARB + fib * EnergyFactors.FIBER
            if (computed >= 80 || e >= 80) {
                val ratio = if (computed > 0) e / computed else Double.MAX_VALUE
                if (ratio !in 0.5..1.6) {
                    out += Issue(true, "能量 ${fmt(e)}kJ 与蛋白质/脂肪/碳水折算的 ${fmt(computed)}kJ 相差过大，可能有数值读错")
                } else if (ratio !in 0.75..1.3) {
                    out += Issue(false, "能量 ${fmt(e)}kJ 与宏量营养素折算的 ${fmt(computed)}kJ 有出入（含糖醇、酒精、有机酸的食品属正常）")
                }
            }
        }

        // 2) 子项 ≤ 母项
        fun sub(child: String, parent: String, label: String) {
            val cv = n[child] ?: return
            val pv = n[parent] ?: return
            // GB 28050 允许 ≤0.5g 标 0（如脂肪 0g、饱和脂肪 0.4g），留 0.5g 余量
            if (cv > pv * 1.02 + 0.5) out += Issue(true, "$label ${fmt(cv)}g 大于${NUTRIENTS[parent]?.name} ${fmt(pv)}g，不合理")
        }
        sub("saturatedFat", "fat", "饱和脂肪")
        sub("transFat", "fat", "反式脂肪")
        sub("monoUnsatFat", "fat", "单不饱和脂肪")
        sub("polyUnsatFat", "fat", "多不饱和脂肪")
        sub("sugar", "carb", "糖")
        val parts = listOfNotNull(n["saturatedFat"], n["transFat"], n["monoUnsatFat"], n["polyUnsatFat"]).sum()
        if (f != null && parts > f * 1.05 + 0.3) out += Issue(false, "各类脂肪之和 ${fmt(parts)}g 大于脂肪 ${fmt(f)}g")

        // 3) 每 100g 宏量营养素之和 ≤ 100g
        if (parsed.basis == "per100g") {
            val sum = (p ?: 0.0) + (f ?: 0.0) + (c ?: 0.0)
            if (sum > 102) out += Issue(true, "每100g 中蛋白质+脂肪+碳水合计 ${fmt(sum)}g，超过 100g")
            n["sodium"]?.let { if (it > 40_000) out += Issue(true, "钠 ${fmt(it)}mg/100g 超过纯食盐含量，可能单位或小数点读错") }
        }

        // 4) NRV% 与数值
        for (row in parsed.rows) {
            val printed = row.nrvPercent ?: continue
            val ref = NUTRIENTS[row.key]?.nrv ?: continue
            if (row.cmp.isNotEmpty() || printed <= 0) continue
            val expect = row.value / ref * 100
            val diff = kotlin.math.abs(expect - printed)
            if (diff > maxOf(3.0, printed * 0.35)) {
                out += Issue(diff > maxOf(10.0, printed * 0.8), "${row.name} ${fmt(row.rawValue)}${row.rawUnit} 对应 NRV 约 ${fmt(expect)}%，标签印的是 ${fmt(printed)}%")
            }
        }
        return out
    }

    private fun fmt(v: Double): String = if (v == Math.floor(v) && v < 1e9) v.toLong().toString() else "%.1f".format(v)
}
