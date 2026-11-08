package com.nutrilens.engine

/** 解析出的单行营养素。 */
data class ParsedRow(
    val key: String,
    val name: String,
    val value: Double,
    val unit: String,
    val rawValue: Double,
    val rawUnit: String,
    val cmp: String,
    val nrvPercent: Double?,
    val raw: String,
    val assumedUnit: Boolean,
    val converted: Boolean,
    val fromFallback: Boolean = false
)

/** 解析结果（对应 JS parseNutritionLabel 返回）。 */
data class ParsedLabel(
    val ok: Boolean,
    val basis: String,
    val basisLabel: String,
    val servingSize: Double?,
    val servingUnit: String,
    val nutrients: Map<String, Double>,
    val rows: List<ParsedRow>,
    val warnings: List<String>,
    val rawText: String
)

/** 供能比单项检查。 */
data class RatioCheck(
    val key: String,
    val label: String,
    val percent: Double,
    val rangeMin: Double,
    val rangeMax: Double,
    val ok: Boolean,
    val severity: String,
    val msg: String
)

/** 供能比分析。 */
data class EnergyAnalysis(
    val totalKJ: Double,
    val labelKJ: Double?,
    val computedKJ: Double,
    val ratios: Map<String, Double>,
    val checks: List<RatioCheck>
)

/** 营养声称。 */
data class Claim(val type: String, val label: String, val severity: String)

/** 营养表明细行。 */
data class NutrientRow(
    val key: String,
    val name: String,
    val unit: String,
    val per100: Double,
    val nrvPercent: Double?,
    val nrv: Double?,
    val claim: Claim?
)

/** 警示/提示项。 */
data class Advisory(
    val key: String,
    val name: String,
    val msg: String,
    val severity: String,
    val value: Double
)

/** 每日上限单项。 */
data class DailyLimitItem(
    val key: String,
    val name: String,
    val per100: Double,
    val unit: String,
    val limit: Double,
    val limitUnit: String,
    val maxGrams: Double,
    val advice: String
)

/** 每日上限结论。 */
data class DailyLimit(
    val items: List<DailyLimitItem>,
    val binding: DailyLimitItem?,
    val servingSize: Double?,
    val maxGrams: Double?,
    val maxServings: Double?
)

/**
 * 综合判定。
 *
 * [missingCore] 是 GB 28050 强制标示项（能量、蛋白质、脂肪、碳水化合物、钠）中未读到的项；
 * [partial] 为 true 表示只缺 1 项、结论基于部分数据，需要向用户标明。
 */
data class Verdict(
    val level: String,
    val title: String,
    val summary: String,
    val missingCore: List<String> = emptyList(),
    val partial: Boolean = false
)

/** 分析总结果（对应 JS analyze 返回）。 */
data class AnalysisResult(
    val ok: Boolean,
    val basis: String,
    val basisLabel: String,
    val servingSize: Double?,
    val normalizable: Boolean,
    val per100: Map<String, Double>,
    val energy: EnergyAnalysis,
    val nutrientRows: List<NutrientRow>,
    val ratioChecks: List<RatioCheck>,
    val warnings: List<Advisory>,
    val dailyLimit: DailyLimit,
    val verdict: Verdict,
    val suggestions: List<String>,
    val parseWarnings: List<String>,
    /** 标签内部一致性校验结果（severe 表示几乎可以肯定读错了）。 */
    val labelIssues: List<LabelCheck.Issue> = emptyList()
) {
    val hasSevereIssue: Boolean get() = labelIssues.any { it.severe }
}

