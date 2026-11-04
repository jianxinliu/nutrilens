package com.nutrilens.app.ai

import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.FoodNutrition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一餐里参与点评的食物，名称与份量都取用户确认后的结果。 */
data class ReviewedFood(val name: String, val tierLabel: String, val grams: Double)

/** 生成一条点评所需的全部输入，便于在测试里直接构造。 */
data class MealReviewInput(
    val mealType: String,
    val eatenAt: Long,
    val foods: List<ReviewedFood>,
    val nutrition: FoodNutrition,
    val target: DailyNutritionTarget,
    val targetIsPersonalized: Boolean
)

/** 当天汇总点评的输入。 */
data class DayReviewInput(
    val dateLabel: String,
    val meals: List<MealReviewInput>,
    val target: DailyNutritionTarget,
    val targetIsPersonalized: Boolean,
    val waterMl: Int = 0
)

/**
 * 餐食点评的提示词与缓存键。
 *
 * 营养数值全部来自本地食物目录，模型只负责「读懂这份数据并说人话」，
 * 所以这里显式禁止它重新计算或编造数字，也禁止诊断、处方和剂量。
 */
object MealReview {

    const val TIMEOUT_MS = 30_000

    private const val MAX_TOKENS = 700

    /** 与 [AiClient.completeText] 搭配使用的输出上限。 */
    val maxTokens: Int get() = MAX_TOKENS

    private val SYSTEM_PROMPT = """
        你是「食鉴 NutriLens」App 里的健康饮食助手，负责在用户记录一餐后给出简短点评，语气温和、务实。
        用户刚记录了一餐或一天的饮食，数据由用户确认、营养值来自本地食物成分表估算。

        写作要求：
        1. 先用一句话给结论，再说 1–2 句具体观察，总长 2–4 句、不超过 120 字。
        2. 只基于给出的数据说话，不要重新估算热量，不要新增未列出的食物，不要编造数字。
        3. 关注结构（蔬菜、蛋白质、主食、油盐）而不是苛责单餐；给了饮水数据时，可顺带一句补水是否足够。语气像朋友提醒，不说教、不制造焦虑。
        4. 给建议时最多一条、可执行、具体到食物或做法（例如「加一份绿叶菜」「主食换成杂粮饭」）。
        5. 不做疾病诊断，不给药物、剂量或治疗方案；涉及疾病时建议咨询医生或注册营养师。
        6. 用中文，平实口语，不用 Markdown 表格、不用项目符号、不堆砌单位。
        7. 数值只引用给出的估算值，并说明是估算。
        8. 留意各餐的用餐时间：如果明显不规律（两餐间隔过长、经常很晚吃、深夜加餐），用一句温和的话提醒规律饮食；用户改过用餐时间就以用户填的为准，不要质疑或反复追问。
    """.trimIndent()

    fun systemPrompt(): String = SYSTEM_PROMPT

    fun mealUserText(input: MealReviewInput): String = buildString {
        appendLine("请点评这一餐：")
        appendLine("餐次：${input.mealType}")
        appendLine("时间：${timeLabel(input.eatenAt)}")
        appendLine("食物：${foodList(input.foods)}")
        appendLine("估算营养：${nutritionText(input.nutrition)}")
        appendLine("每日参考目标：${targetText(input.target, input.targetIsPersonalized)}")
        append("请按系统要求输出 2–4 句中文点评。")
    }

    fun dayUserText(input: DayReviewInput): String = buildString {
        appendLine("请点评这一天的饮食（${input.dateLabel}）：")
        if (input.meals.isEmpty()) {
            appendLine("今天还没有记录任何餐食。")
        } else {
            input.meals.forEach { meal ->
                appendLine("- ${meal.mealType} ${timeLabel(meal.eatenAt)}：${foodList(meal.foods)}；${nutritionText(meal.nutrition)}")
            }
            appendLine("合计：${nutritionText(totalOf(input.meals))}")
        }
        if (input.waterMl > 0) appendLine("饮水：约 ${input.waterMl} ml")
        appendLine("每日参考目标：${targetText(input.target, input.targetIsPersonalized)}")
        append("请按系统要求输出 2–4 句中文总结，指出最值得调整的一点。")
    }

    /**
     * 点评缓存键：只有食物、份量、营养和目标变化时才需要重新生成。
     * 时间精确到分钟，避免同一天重复记录相同餐食时命中旧文案。
     */
    fun mealSignature(input: MealReviewInput): String = buildString {
        append(input.mealType).append('|')
        append(input.eatenAt / 60_000L).append('|')
        input.foods.forEach { append(it.name).append(':').append(it.tierLabel).append(':').append(it.grams.toInt()).append(';') }
        append('|').append(nutritionKey(input.nutrition))
        append('|').append(targetKey(input.target, input.targetIsPersonalized))
    }

    fun daySignature(input: DayReviewInput): String = buildString {
        append(input.dateLabel).append('|')
        input.meals.forEach { append(mealSignature(it)).append('#') }
        append('|').append(nutritionKey(totalOf(input.meals)))
        append('|').append("water=").append(input.waterMl)
        append('|').append(targetKey(input.target, input.targetIsPersonalized))
    }

    private fun totalOf(meals: List<MealReviewInput>): FoodNutrition =
        meals.fold(FoodNutrition.ZERO) { acc, meal -> acc + meal.nutrition }

    private fun foodList(foods: List<ReviewedFood>): String =
        if (foods.isEmpty()) "未记录具体食物"
        else foods.joinToString("、") { "${it.name}（${it.tierLabel}，约 ${it.grams.toInt()}g）" }

    private fun nutritionText(n: FoodNutrition): String =
        "约 ${n.kcal.toInt()} 千卡，蛋白质 ${n.protein.toInt()}g，脂肪 ${n.fat.toInt()}g，碳水 ${n.carbs.toInt()}g，膳食纤维 ${n.fiber.toInt()}g，钠 ${n.sodium.toInt()}mg"

    private fun targetText(target: DailyNutritionTarget, personalized: Boolean): String =
        "${if (personalized) "按个人资料估算" else "通用成人参考"} ${target.kcal.toInt()} 千卡、" +
            "蛋白质 ${target.proteinGrams.toInt()}g、脂肪 ${target.fatGrams.toInt()}g、碳水 ${target.carbsGrams.toInt()}g"

    private fun nutritionKey(n: FoodNutrition): String =
        listOf(n.kcal, n.protein, n.fat, n.carbs, n.fiber, n.sodium).joinToString(",") { java.lang.Double.toHexString(it) }

    private fun targetKey(target: DailyNutritionTarget, personalized: Boolean): String =
        listOf(target.kcal, target.proteinGrams, target.fatGrams, target.carbsGrams, target.fiberGrams, target.sodiumMg)
            .joinToString(",") { java.lang.Double.toHexString(it) } + ",$personalized"

    private fun timeLabel(epochMillis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
}
