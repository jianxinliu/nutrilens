package com.nutrilens.app.ai

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一天里的一餐（供当日小结使用）：只含名称、分类与用户看到的定性评价。 */
data class DayMealInput(
    val mealType: String,
    val eatenAt: Long,
    val foods: List<String>,
    val categories: List<String>,
    val review: String = ""
)

/** 当天定性小结的输入。 */
data class DayReviewInput(
    val dateLabel: String,
    val meals: List<DayMealInput>,
    val waterMl: Int = 0,
    /** 本地规则引擎给出的膳食结构摘要（多样性、需注意的维度、特定人群关注点）。 */
    val structureSummary: String = "",
    /** 用户的个人情况与目标（人群、饮食目标、忌口等，来自本地记忆），用于个性化解读。 */
    val profile: String = ""
)

/**
 * 当日饮食小结的提示词与缓存键。
 *
 * 记录里只有食物名称与大致分类，没有精确营养数据，所以这里明确要求模型
 * 只做定性描述、不编造数字、不做诊断。
 */
object MealReview {

    const val TIMEOUT_MS = 30_000

    private const val MAX_TOKENS = 400

    /** 与 [AiClient.completeText] 搭配使用的输出上限。 */
    val maxTokens: Int get() = MAX_TOKENS

    private val SYSTEM_PROMPT = """
        你是「食鉴 NutriLens」App 里的饮食陪伴助手，负责在用户记录一天的饮食后给一段简短的定性小结，语气温和、务实。
        用户记录的是食物的名称与大致分类，没有精确的热量或营养素数据。

        写作要求：
        1. 先用一句话给结论，再说 1–2 句具体观察，总长 2–4 句、不超过 120 字。
        2. 只根据给出的食物与分类说话，不要编造热量或营养数值，不要新增未列出的食物。
        3. 关注结构（有无主食、蛋白质、蔬菜、水果）与规律，而不是苛责单餐；给了饮水数据时，可顺带一句补水是否足够。
        4. 最多给一条可执行建议（例如「加一份绿叶菜」「主食换成杂粮」），语气像朋友提醒，不说教、不制造焦虑。
        4b. 若给出了「个人情况与目标」或特定人群关注，请结合它说明「对你意味着什么」，并给 1–2 条今天就能做的具体补法（要落到具体食物，不要泛泛而谈）；没有提供时不要臆测用户身份。
        5. 不做疾病诊断，不给药物、剂量或治疗方案；涉及疾病时建议咨询医生或注册营养师。
        6. 用中文口语，不用 Markdown、不用项目符号。
    """.trimIndent()

    fun systemPrompt(): String = SYSTEM_PROMPT

    fun dayUserText(input: DayReviewInput): String = buildString {
        appendLine("请小结这一天的饮食（${input.dateLabel}）：")
        if (input.meals.isEmpty()) {
            appendLine("今天还没有记录任何餐食。")
        } else {
            input.meals.forEach { meal ->
                val foods = if (meal.foods.isEmpty()) "未记录具体食物" else meal.foods.joinToString("、")
                val cats = if (meal.categories.isEmpty()) "" else "（${meal.categories.joinToString("、")}）"
                appendLine("- ${meal.mealType} ${timeLabel(meal.eatenAt)}：$foods$cats")
            }
        }
        if (input.waterMl > 0) appendLine("饮水：约 ${input.waterMl} ml")
        if (input.profile.isNotBlank()) appendLine("个人情况与目标：${input.profile}")
        if (input.structureSummary.isNotBlank()) appendLine("膳食结构评估：${input.structureSummary}")
        append("请按系统要求输出 2–4 句中文小结，指出最值得调整的一点。")
    }

    /** 小结缓存键：日期、各餐食物/分类、饮水任一变化都需要重新生成。 */
    fun daySignature(input: DayReviewInput): String = buildString {
        append(input.dateLabel).append('|')
        input.meals.forEach { meal ->
            append(meal.mealType).append(':')
            meal.foods.forEach { append(it).append(',') }
            append('|').append(meal.categories.joinToString(",")).append('#')
        }
        append("water=").append(input.waterMl)
        append("|structure=").append(input.structureSummary)
        append("|profile=").append(input.profile)
    }

    private fun timeLabel(epochMillis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
}
