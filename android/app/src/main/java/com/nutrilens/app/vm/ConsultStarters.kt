package com.nutrilens.app.vm

/**
 * 咨询页空态的三个开场问题。按用户最近扫过/吃过/记过的东西本地生成，不额外调模型。
 * 数据不足时回落到通用问题，保证永远是 3 条。
 */
internal object ConsultStarters {

    val DEFAULT: List<String> = listOf(
        "帮我看看最近扫的食品哪个更健康？",
        "减脂期晚餐怎么搭配比较好？",
        "高血压要避开哪些食品？"
    )

    private val GOAL_WORDS = listOf("减脂", "减肥", "增重", "增肌", "控糖", "血糖", "备孕", "孕期")
    private val HEALTH_WORDS = listOf("高血压", "高血脂", "痛风", "过敏", "乳糖", "素食", "糖尿病", "肾病")

    fun build(
        scanTitles: List<String>,
        mealCount: Int,
        mealKcal: Double,
        memoryTexts: List<String>,
        recentConsultTitle: String?
    ): List<String> {
        val out = LinkedHashSet<String>()

        scanTitles.firstOrNull { it.isNotBlank() }?.let { title ->
            out += "「${title.take(14)}」适合经常吃吗？"
        }
        if (mealCount > 0) {
            out += if (mealKcal > 0) "今天已记约 ${mealKcal.toInt()} 千卡，晚餐怎么安排？" else "今天的饮食还缺点什么？"
        }
        memoryTexts.firstOrNull { text -> GOAL_WORDS.any { text.contains(it) } }?.let { text ->
            out += "${text.take(12)}，平时怎么吃更合适？"
        }
        memoryTexts.firstOrNull { text -> HEALTH_WORDS.any { text.contains(it) } }?.let { text ->
            out += "${text.take(12)}，挑食品要注意什么？"
        }
        if (out.size < 3) {
            recentConsultTitle?.takeIf { it.isNotBlank() }?.let { out += "继续聊「${it.take(12)}」" }
        }

        return (out.toList() + DEFAULT).distinct().take(3)
    }
}
