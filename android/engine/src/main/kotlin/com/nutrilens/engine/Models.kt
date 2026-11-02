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

/** 综合判定。 */
data class Verdict(val level: String, val title: String, val summary: String)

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

/** OCR 识别目标：营养成分表 / 配料表（影响候选文本评分与版面重组策略）。 */
enum class OcrMode { NUTRITION, INGREDIENTS }

/** 端侧 OCR 抽象：输入图片（Bitmap/字节由平台层适配），输出原始文本行。 */
interface OcrEngine {
    val name: String
    fun recognize(image: OcrInput): OcrResult
    fun close() {}
}

/** OCR 输入（纯数据，避免引擎层依赖 Android Bitmap）。 */
data class OcrInput(
    val width: Int,
    val height: Int,
    /** 每个像素一个 int（0xAARRGGBB 打包），行优先，长度 = width*height。 */
    val argb: IntArray,
    /** 识别目标；默认营养成分表。 */
    val mode: OcrMode = OcrMode.NUTRITION
)

data class OcrLine(val text: String, val confidence: Float, val box: List<Pair<Int, Int>> = emptyList())

/**
 * OCR 结果。medianTextPx / meanConfidence 是拍摄质量信号：
 * 文字框高度中位数（原图像素）偏小说明字太小或离得太远；平均置信度偏低说明模糊、反光或失焦。
 */
data class OcrResult(
    val lines: List<OcrLine>,
    val fullText: String,
    val engine: String,
    val debug: String = "",
    val medianTextPx: Int = 0,
    val meanConfidence: Float = 0f
)
