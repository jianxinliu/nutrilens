package com.nutrilens.app.ai

/**
 * 按用途给模型参数：识别、查证、点评这类需要严谨的任务压低温度；
 * 健康咨询允许发散，用用户自己设置的温度。
 *
 * 温度不是全局一个值：识别类必须可复现，咨询类才需要表达上的变化。
 */
object AiParams {

    /** 需要严格照格式/事实输出的用途，温度固定 0。 */
    private val STRICT = setOf(
        AiPurpose.RECOGNIZE_NUTRITION,
        AiPurpose.RECOGNIZE_INGREDIENTS,
        AiPurpose.RECOGNIZE_MEAL,
        AiPurpose.RECOGNIZE_PRODUCT,
        AiPurpose.LOOKUP_FOOD,
        AiPurpose.LOOKUP_STANDARD,
        AiPurpose.LOOKUP_GI
    )

    /** 写作类但要求克制、不编造，温度压低。 */
    private val RESTRAINED = setOf(
        AiPurpose.REVIEW_MEAL,
        AiPurpose.REVIEW_DAY,
        AiPurpose.DIET_SCHOOL_SAMPLE,
        AiPurpose.REVIEW_PRODUCT,
        AiPurpose.CONSULT_TITLE,
        AiPurpose.CONSULT_STARTERS
    )

    /** 解读标签、咨询，需要一点表达变化，但不该天马行空。 */
    private val SEMI_STRICT = setOf(
        AiPurpose.CONSULT_NUTRITION,
        AiPurpose.CONSULT_INGREDIENTS
    )

    fun temperature(purpose: String, configured: Double): Double = when (purpose) {
        in STRICT -> 0.0
        in RESTRAINED -> 0.2
        in SEMI_STRICT -> configured.coerceIn(0.2, 0.4)
        AiPurpose.CONSULT_GENERAL -> configured.coerceIn(0.5, 1.0)
        else -> configured
    }
}
