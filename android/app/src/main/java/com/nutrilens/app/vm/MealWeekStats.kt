package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietDayReport
import com.nutrilens.engine.DietFood
import com.nutrilens.engine.DietMeal
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietWeek
import com.nutrilens.engine.DietWeekDay
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.FoodTag
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.SpecialGroup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 近 7 天饮食的定性汇总与本地提示。纯本地计算，不调用模型，不涉及热量。
 */
object MealWeekStats {

    data class DayDetail(
        val dateKey: String,
        val label: String,
        val mealCount: Int,
        val foods: List<MealFoodEntry>,
        val meals: List<MealEntity>,
        /** 当天的膳食结构评估；无记录时为空报告。 */
        val report: DietDayReport = DietQuality.analyzeDay(emptyList())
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

    /** 近 7 天（含今天）每天一条，带上当天记录与结构评估，按时间升序。 */
    fun byDay(meals: List<MealEntity>, now: Long, groups: Set<SpecialGroup> = emptySet()): List<DayDetail> {
        val grouped = meals.groupBy { dayKey(it.eatenAt) }
        val todayKey = dayKey(now)
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(now) }
        cal.add(Calendar.DAY_OF_MONTH, -6)
        return (0 until 7).map {
            val ts = cal.timeInMillis
            val key = dayKey(ts)
            val list = grouped[key].orEmpty().sortedBy { it.eatenAt }
            val foods = list.flatMap { MealItemsCodec.decode(it.itemsJson).foods }
            val dietMeals = list.map { meal ->
                DietMeal(
                    mealType = meal.mealType,
                    eatenAt = meal.eatenAt,
                    foods = MealItemsCodec.decode(meal.itemsJson).foods
                        .filter { it.name.isNotBlank() }
                        .map { DietFood(it.name, it.category, it.tags.mapNotNull { t -> FoodTag.fromKey(t) }.toSet()) }
                )
            }
            // 今天可能还没过完：只按已过用餐时间的正餐判断规律，历史日期按完整一天。
            val report = DietQuality.analyzeDay(dietMeals, groups = groups, now = now.takeIf { key == todayKey })
            DayDetail(key, label(ts), list.size, foods, list, report)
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

    /** 基于结构评估的定性提示，不做营养数值判断。 */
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
