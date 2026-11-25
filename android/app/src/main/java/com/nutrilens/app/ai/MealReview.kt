package com.nutrilens.app.ai

import com.nutrilens.engine.MealClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一天里的一餐（供当日小结使用）：名称、分类、可选估算热量、情境与餐后体感。 */
data class DayMealInput(
    val mealType: String,
    val eatenAt: Long,
    val foods: List<String>,
    val categories: List<String>,
    /** 这一餐里已识别包装的配料原文。没有则为空。 */
    val ingredients: List<String> = emptyList(),
    val review: String = "",
    val kcal: Int? = null,
    val context: String = "",
    val satiety: String = "",
    val feelings: Set<String> = emptySet()
)

/** 当天小结的输入（融合膳食结构 + 估算营养进度 + 餐后体感 + 个人目标）。 */
data class DayReviewInput(
    val dateLabel: String,
    val meals: List<DayMealInput>,
    val waterMl: Int = 0,
    /** 本地规则引擎给出的膳食结构摘要（多样性、需注意的维度、特定人群关注点）。 */
    val structureSummary: String = "",
    /** 估算营养与目标对照（可选，例如「已摄入约 1240/1900 kcal，蛋白 58/95g」）。 */
    val nutritionSummary: String = "",
    /** 用户的个人情况与目标（人群、饮食目标、忌口等，来自本地记忆），用于个性化解读。 */
    val profile: String = "",
    /**
     * 生成点评的时刻；大于 0 表示「今天、而且可能还没过完」。
     * 为 0 时按完整一天处理（历史日期或单测）。
     */
    val nowMillis: Long = 0L
)

/**
 * 当日饮食小结的提示词与缓存键。
 */
object MealReview {

    const val TIMEOUT_MS = 30_000

    private const val MAX_TOKENS = 400

    /** 与 [AiClient.completeText] 搭配使用的输出上限。 */
    val maxTokens: Int get() = MAX_TOKENS

    private val SYSTEM_PROMPT = """
        你是「食鉴 NutriLens」App 里的温暖饮食陪伴助手，负责在用户记录一天的饮食后给一段简短、贴心、务实的小结。

        写作要求：
        1. 先用一句话给温暖的整体判断，再说 1–2 句具体观察，总长 2–4 句、不超过 120 字。
        2. 只根据给出的食物、分类、估算宏量、餐后体感与结构摘要说话，不要编造未给出的数字或食物。
        2b. 食物若是混合饮品或调配饮料，按其中的主要食材分开看营养，不要只评价饮料这个名字。例如姜黄柠檬饮要分别看姜黄和柠檬。给出了配料表时，以配料表里靠前的食材为准；没有配料表时只拆名称里能确定的食材，不确定的不要编。
        3. 关注结构（蔬果、蛋白、全谷、油盐）、规律与饱腹/体感反馈；给了估算热量或蛋白目标时，顺带点出余量或蛋白缺口，但绝不制造热量焦虑。
        3b. 若用户消息说明「今天还没过完」，只评价已经到时间的餐次：未到时间的餐次不算漏餐，也不要因此说三餐不规律；重点说现在已经吃得如何，以及后面几顿怎么补。
        4. 给出一条具体可照抄的下一步建议（例如「晚餐加一份清炒西兰花 + 掌心大小鱼或豆腐」），像了解用户的朋友，不说教。
        4b. 若给出了「个人情况与目标」、特定人群关注或餐后体感（如犯困/胀气/吃撑），请结合它说明「对你意味着什么」并回应体感；没有提供时不要臆测。
        5. 不做疾病诊断，不给药物、剂量或治疗方案；涉及疾病时建议咨询医生或注册营养师。
        6. 用中文口语，不用 Markdown、不用项目符号。
        7. 若「个人情况与目标」提到需要定时服用的药物（如随餐、早餐后），只在当前时段与它相关时提一句饮食安排；其他时段不要重复提醒服药，也不建议改变药量或服用时间。
    """.trimIndent()

    fun systemPrompt(): String = SYSTEM_PROMPT

    fun dayUserText(input: DayReviewInput): String = buildString {
        val phase = if (input.nowMillis > 0) MealClock.phaseOf(input.nowMillis) else null
        val dayInProgress = phase != null && phase.upcomingMainMeals.isNotEmpty()
        appendLine(
            if (dayInProgress) "请小结今天到目前为止的饮食（${input.dateLabel}）："
            else "请小结这一天的饮食（${input.dateLabel}）："
        )
        if (phase != null) {
            val time = MealClock.timeLabel(input.nowMillis)
            if (phase.upcomingMainMeals.isNotEmpty()) {
                appendLine("现在是 $time（${phase.label}），今天还没过完。")
                appendLine("还没到时间的餐次：${phase.upcomingMainMeals.joinToString("、")}（不要当成漏餐或没吃）。")
            } else {
                appendLine("现在是 $time（${phase.label}）。")
            }
        }
        if (input.meals.isEmpty()) {
            appendLine("今天还没有记录任何餐食。")
        } else {
            input.meals.forEach { meal ->
                val foods = if (meal.foods.isEmpty()) "未记录具体食物" else meal.foods.joinToString("、")
                val cats = if (meal.categories.isEmpty()) "" else "（${meal.categories.joinToString("、")}）"
                val ingredients = meal.ingredients
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(3)
                    .joinToString("；")
                    .take(180)
                val extra = buildList {
                    meal.kcal?.takeIf { it > 0 }?.let { add("约${it}kcal") }
                    if (meal.context.isNotBlank()) add(meal.context)
                    if (meal.satiety.isNotBlank()) add(meal.satiety)
                    if (meal.feelings.isNotEmpty()) add("餐后" + meal.feelings.joinToString("/"))
                }
                val suffix = if (extra.isEmpty()) "" else " [${extra.joinToString("·")}]"
                appendLine("- ${meal.mealType} ${timeLabel(meal.eatenAt)}：$foods$cats$suffix")
                if (ingredients.isNotEmpty()) appendLine("  配料：${ingredients}")
            }
        }
        if (input.waterMl > 0) appendLine("饮水：约 ${input.waterMl} ml")
        if (input.nutritionSummary.isNotBlank()) appendLine("营养估算进度：${input.nutritionSummary}")
        if (input.profile.isNotBlank()) appendLine("个人情况与目标：${input.profile}")
        if (input.structureSummary.isNotBlank()) appendLine("膳食结构评估：${input.structureSummary}")
        append(
            if (dayInProgress && input.meals.isNotEmpty()) {
                "请按系统要求输出 2–4 句中文小结：先评价现在已经吃了的餐食，再说后面几顿（" +
                    phase.upcomingMainMeals.joinToString("、") + "）怎么补。"
            } else {
                "请按系统要求输出 2–4 句中文小结，指出最值得调整的一点。"
            }
        )
    }

    /**
     * 小结缓存键：日期、各餐食物/分类/体感/热量、饮水、营养进度、结构摘要、画像任一变化都需要重新生成。
     */
    fun daySignature(input: DayReviewInput): String = buildString {
        append(input.dateLabel).append('|')
        input.meals.forEach { meal ->
            append(meal.mealType).append('@').append(meal.eatenAt).append(':')
            meal.foods.forEach { append(it).append(',') }
            append('|').append(meal.categories.joinToString(","))
            if (meal.ingredients.isNotEmpty()) append("|ingredients=").append(meal.ingredients.joinToString(","))
            if (meal.kcal != null) append('|').append(meal.kcal)
            if (meal.context.isNotBlank()) append('|').append(meal.context)
            if (meal.satiety.isNotBlank()) append('|').append(meal.satiety)
            if (meal.feelings.isNotEmpty()) append('|').append(meal.feelings.sorted().joinToString(","))
            append('#')
        }
        append("water=").append(input.waterMl)
        append("|nut=").append(input.nutritionSummary)
        append("|structure=").append(input.structureSummary)
        append("|profile=").append(input.profile)
        if (input.nowMillis > 0) append("|phase=").append(MealClock.phaseOf(input.nowMillis).key)
    }

    private fun timeLabel(epochMillis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
}
