package com.nutrilens.app.vm

import java.util.Calendar

/**
 * 咨询页空态的三个开场问题。按用户最近扫过/吃过/记过的东西本地生成，不额外调模型。
 * 数据不足时按当前时段推测此刻最可能想问什么，再回落到通用问题，保证永远是 3 条。
 */
internal object ConsultStarters {

    val DEFAULT: List<String> = listOf(
        "帮我看看最近扫的食品哪个更健康？",
        "减脂期晚餐怎么搭配比较好？",
        "高血压要避开哪些食品？"
    )

    private val GOAL_WORDS = listOf("减脂", "减肥", "增重", "增肌", "控糖", "血糖", "备孕", "孕期")
    private val HEALTH_WORDS = listOf("高血压", "高血脂", "痛风", "过敏", "乳糖", "素食", "糖尿病", "肾病")

    /** 扫描记录里常见的非食品标题，不能套进「适合经常吃吗」。 */
    private val NON_FOOD_TITLES = listOf(
        "营养成分表", "配料表", "食品标签", "识别结果", "标签", "未知", "未识别",
        "nutrition", "ingredient", "label"
    )

    fun build(
        scanTitles: List<String>,
        mealCount: Int,
        mealKcal: Double,
        memoryTexts: List<String>,
        recentConsultTitle: String?,
        now: Long = System.currentTimeMillis()
    ): List<String> {
        val slot = slotOf(now)
        val out = LinkedHashSet<String>()

        scanTitles.firstOrNull { isFoodTitle(it) }?.let { title ->
            out += "「${title.take(14)}」适合经常吃吗？"
        }
        if (mealCount > 0) {
            out += when (slot) {
                "早餐", "上午" -> "今天已记约 ${mealKcal.toInt()} 千卡，午餐怎么安排？"
                "午餐", "下午" -> "今天已记约 ${mealKcal.toInt()} 千卡，晚餐怎么安排？"
                "晚餐", "晚上" -> "今天已记约 ${mealKcal.toInt()} 千卡，晚上饿了能吃什么？"
                else -> "今天已记约 ${mealKcal.toInt()} 千卡，现在想吃点什么合适？"
            }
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

        return (out.toList() + timeQuestions(slot) + DEFAULT).distinct().take(3)
    }

    /** 真食品名才可套进「适合经常吃吗」；纯标签类标题会生成怪句。 */
    internal fun isFoodTitle(title: String): Boolean {
        val t = title.trim()
        if (t.length < 2) return false
        val lower = t.lowercase()
        return NON_FOOD_TITLES.none { lower == it.lowercase() || lower.startsWith(it.lowercase()) }
    }

    /** 当前时段：一天里不同时间，用户打开咨询页想问的事不一样。 */
    internal fun slotOf(now: Long): String {
        val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..9 -> "早餐"
            in 10..11 -> "上午"
            in 12..14 -> "午餐"
            in 15..17 -> "下午"
            in 18..21 -> "晚餐"
            in 22..23 -> "晚上"
            else -> "深夜"
        }
    }

    private fun timeQuestions(slot: String): List<String> = when (slot) {
        "早餐" -> listOf(
            "早餐怎么搭配更扛饿？",
            "早上赶时间，路上能买点什么吃？",
            "空腹喝咖啡或牛奶要紧吗？"
        )
        "上午" -> listOf(
            "上午加餐吃什么不容易长胖？",
            "早饭没吃好，中午怎么补？",
            "工作时总想吃零食，怎么选？"
        )
        "午餐" -> listOf(
            "点外卖怎么选更健康？",
            "中午吃多少算合适？",
            "午餐重口味，晚餐怎么平衡？"
        )
        "下午" -> listOf(
            "下午想吃甜的，怎么选？",
            "下午茶怎么吃不影响晚饭？",
            "下午犯困，吃什么能提神又不长胖？"
        )
        "晚餐" -> listOf(
            "晚餐吃什么不容易长胖？",
            "晚餐吃太晚有影响吗？",
            "晚上应酬多，怎么控制？"
        )
        "晚上" -> listOf(
            "晚上饿了能吃点什么？",
            "睡前喝牛奶合适吗？",
            "夜宵怎么吃影响小一点？"
        )
        else -> listOf(
            "熬夜了，第二天饮食怎么调整？",
            "半夜饿了吃什么影响小？",
            "睡眠不足会影响体重吗？"
        )
    }
}
