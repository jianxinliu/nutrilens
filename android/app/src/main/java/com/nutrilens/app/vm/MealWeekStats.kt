package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietDayReport
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.DietWeek
import com.nutrilens.engine.DietWeekDay
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.MealCompanion
import com.nutrilens.engine.PersonalPattern
import com.nutrilens.engine.SpecialGroup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 近 7 天饮食汇总（膳食结构 + 营养趋势 + 个人体感/场景规律）。纯本地计算，不调用模型。
 */
object MealWeekStats {

    data class DayDetail(
        val dateKey: String,
        val label: String,
        val mealCount: Int,
        val foods: List<MealFoodEntry>,
        val meals: List<MealEntity>,
        /** 当天的膳食结构评估；无记录时为空报告。 */
        val report: DietDayReport = DietQuality.analyzeDay(emptyList()),
        /** 当天估算营养总计（若该天记录含营养估算）。 */
        val nutrition: FoodNutrition? = null
    ) {
        val categories: List<String> get() = MealCategories.orderedPresent(foods.map { it.category }.toSet())
        val hasVegetable: Boolean get() = MealCategories.VEGETABLE in categories
        val hasProtein: Boolean get() = MealCategories.PROTEIN in categories

        fun statusOf(dimensionId: String): DietStatus =
            report.dimensions.firstOrNull { it.id == dimensionId }?.status ?: DietStatus.INFO
    }

    data class Insight(val text: String, val tone: Tone)

    enum class Tone { INFO, WARN, GOOD }

    private fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayKey(ts: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
    private fun label(ts: Long): String = SimpleDateFormat("MM/dd", Locale.US).format(Date(ts))

    /** 近 [days] 天（含今天）每天一条，带上当天记录、结构评估与营养总计，按时间升序。 */
    fun byDay(
        meals: List<MealEntity>,
        now: Long,
        groups: Set<SpecialGroup> = emptySet(),
        days: Int = 7
    ): List<DayDetail> {
        val window = days.coerceIn(1, 14)
        val grouped = meals.groupBy { dayKey(it.eatenAt) }
        val todayKey = dayKey(now)
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(now) }
        cal.add(Calendar.DAY_OF_MONTH, -(window - 1))
        return (0 until window).map {
            val ts = cal.timeInMillis
            val key = dayKey(ts)
            val list = grouped[key].orEmpty().sortedBy { it.eatenAt }
            val foods = list.flatMap { MealItemsCodec.decode(it.itemsJson).foods }
            val dietMeals = list.map { it.toDietMeal() }
            // 今天可能还没过完：只按已过用餐时间的正餐判断规律，历史日期按完整一天。
            val report = DietQuality.analyzeDay(dietMeals, groups = groups, now = now.takeIf { key == todayKey })
            val mealNuts = list.mapNotNull { it.resolvedNutrition() }
            val nut = if (mealNuts.isNotEmpty()) mealNuts.fold(FoodNutrition.ZERO) { a, b -> a + b } else null
            DayDetail(key, label(ts), list.size, foods, list, report, nut)
                .also { cal.add(Calendar.DAY_OF_MONTH, 1) }
        }
    }

    /**
     * 近 7 天膳食结构周报：把每天的 [DayDetail.report] 聚合成亮点 / 需注意 / 下周补法。
     * 纯本地，食物种类按名称跨天去重。
     */
    fun weekReport(days: List<DayDetail>): DietWeekReport {
        val weekDays = days.map { DietWeekDay(it.dateKey, it.report) }
        val names = days.flatMap { it.foods.map { f -> f.name.trim() } }.filter { it.isNotEmpty() }.toSet()
        return DietWeek.analyze(weekDays, names)
    }

    /** 个人规律发现（结合场景、饱腹感、餐后体感与热量/蛋白节奏）。今天未过完时不计入多日均值。 */
    fun personalPatterns(
        days: List<DayDetail>,
        target: DailyNutritionTarget? = null,
        todayDateKey: String? = null,
        nowMillis: Long = 0L
    ): List<PersonalPattern> {
        val records = days.flatMap { day -> day.meals.map { it.toCompanionRecord(day.dateKey) } }
        return MealCompanion.analyzePatterns(records, target, todayDateKey, nowMillis)
    }

    /** 连续记录天数。传入的天数窗口决定上限，调用方可用 14 天而不是只看近 7 天。 */
    fun streakDays(days: List<DayDetail>): Int {
        val recorded = days.filter { it.mealCount > 0 }.map { it.dateKey }.toSet()
        val desc = days.map { it.dateKey }.reversed()
        return MealCompanion.computeStreak(recorded, desc)
    }

    /** 基于结构评估的定性提示。 */
    fun insights(days: List<DayDetail>): List<Insight> {
        val recorded = days.filter { it.mealCount > 0 }
        if (recorded.isEmpty()) {
            return listOf(Insight("近 7 天还没有餐食记录，先从拍下第一餐开始吧。", Tone.INFO))
        }
        val out = ArrayList<Insight>()
        if (recorded.size < 3) {
            out.add(Insight("近 7 天只记录了 ${recorded.size} 天，坚持记录更能看出规律。", Tone.INFO))
        }
        val warnDays = recorded.count { it.report.hasWarn }
        if (warnDays > 0) {
            out.add(Insight("有 $warnDays 天在膳食结构上有需要注意的地方，具体见每天的结构评估。", if (warnDays >= 3) Tone.WARN else Tone.INFO))
        }
        val noVegFruit = recorded.count { it.statusOf(DietQuality.ID_VEG_FRUIT) == DietStatus.WARN }
        if (noVegFruit > 0) {
            out.add(Insight("有 $noVegFruit 天没吃到蔬菜或水果，注意补充绿叶菜与新鲜水果。", if (noVegFruit >= 3) Tone.WARN else Tone.INFO))
        }
        val noProtein = recorded.count { it.statusOf(DietQuality.ID_PROTEIN) != DietStatus.GOOD }
        if (noProtein > 0) {
            out.add(Insight("有 $noProtein 天蛋白来源不足或偏单一，可换着吃鱼、蛋、豆制品和瘦肉。", if (noProtein >= 3) Tone.WARN else Tone.INFO))
        }
        if (out.isEmpty()) {
            out.add(Insight("过去一周有 ${recorded.size} 天记录，膳食结构比较齐全，继续保持。", Tone.GOOD))
        }
        return out
    }
}
