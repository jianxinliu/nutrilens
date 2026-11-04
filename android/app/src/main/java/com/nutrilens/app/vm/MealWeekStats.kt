package com.nutrilens.app.vm

import com.nutrilens.engine.DailyNutritionTarget
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 近 7 天饮食汇总与本地规则洞察。纯本地计算，不调用模型。
 * 只做描述性提示（记录天数、能量与蛋白质是否偏离目标、钠偏高天数），不做诊断。
 */
object MealWeekStats {

    data class DayBucket(
        val dateKey: String,
        val label: String,
        val kcal: Double,
        val proteinG: Double,
        val sodiumMg: Double,
        val mealCount: Int
    )

    /** 某一天的汇总 + 当天记录，供周视图展开。 */
    data class DayDetail(
        val dateKey: String,
        val label: String,
        val kcal: Double,
        val proteinG: Double,
        val sodiumMg: Double,
        val meals: List<com.nutrilens.app.data.MealEntity>
    )

    data class Insight(val text: String, val tone: Tone)

    enum class Tone { INFO, WARN, GOOD }

    private fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayKey(ts: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
    private fun label(ts: Long): String = SimpleDateFormat("MM/dd", Locale.US).format(Date(ts))

    /** 近 7 天（含今天）每天一条，带上当天记录，按时间升序。 */
    fun byDay(meals: List<com.nutrilens.app.data.MealEntity>, now: Long): List<DayDetail> {
        val grouped = meals.groupBy { dayKey(it.eatenAt) }
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDay(now) }
        cal.add(Calendar.DAY_OF_MONTH, -6)
        return (0 until 7).map {
            val ts = cal.timeInMillis
            val key = dayKey(ts)
            val list = grouped[key].orEmpty().sortedBy { it.eatenAt }
            DayDetail(
                dateKey = key,
                label = label(ts),
                kcal = list.mapNotNull { it.kcalMid }.sum(),
                proteinG = list.mapNotNull { it.proteinG }.sum(),
                sodiumMg = list.mapNotNull { it.sodiumMg }.sum(),
                meals = list
            ).also { cal.add(Calendar.DAY_OF_MONTH, 1) }
        }
    }

    /** 近 7 天（含今天）按天聚合，按时间升序。 */
    fun last7Days(
        meals: List<Pair<Long, Triple<Double, Double, Double>>>,
        now: Long
    ): List<DayBucket> {
        val todayStart = startOfDay(now)
        val cal = Calendar.getInstance()
        val buckets = ArrayList<DayBucket>(7)
        for (i in 6 downTo 0) {
            cal.timeInMillis = todayStart
            cal.add(Calendar.DAY_OF_MONTH, -i)
            val start = cal.timeInMillis
            val end = start + 24L * 60 * 60 * 1000
            val dayMeals = meals.filter { it.first in start until end }
            buckets.add(
                DayBucket(
                    dateKey = dayKey(start),
                    label = label(start),
                    kcal = dayMeals.sumOf { it.second.first },
                    proteinG = dayMeals.sumOf { it.second.second },
                    sodiumMg = dayMeals.sumOf { it.second.third },
                    mealCount = dayMeals.size
                )
            )
        }
        return buckets
    }

    fun insights(buckets: List<DayBucket>, target: DailyNutritionTarget): List<Insight> {
        val recorded = buckets.filter { it.mealCount > 0 }
        if (recorded.isEmpty()) {
            return listOf(Insight("近 7 天还没有餐食记录，先从拍下第一餐开始吧。", Tone.INFO))
        }
        val out = ArrayList<Insight>()
        if (recorded.size < 3) {
            out.add(Insight("近 7 天只记录了 ${recorded.size} 天，数据还少；坚持记录才能看出规律。", Tone.INFO))
        }
        val avgKcal = recorded.sumOf { it.kcal } / recorded.size
        val tKcal = target.kcal
        if (tKcal > 0) {
            when {
                avgKcal > tKcal * 1.1 -> out.add(Insight("记录日平均 ${avgKcal.toInt()} 千卡，高于目标 ${tKcal.toInt()}，注意总量。", Tone.WARN))
                avgKcal < tKcal * 0.7 -> out.add(Insight("记录日平均 ${avgKcal.toInt()} 千卡，明显低于目标 ${tKcal.toInt()}，确认是否漏记或吃太少。", Tone.WARN))
                else -> out.add(Insight("记录日平均 ${avgKcal.toInt()} 千卡，接近目标 ${tKcal.toInt()}。", Tone.GOOD))
            }
        }
        val avgProtein = recorded.sumOf { it.proteinG } / recorded.size
        if (target.proteinGrams > 0 && avgProtein < target.proteinGrams * 0.7) {
            out.add(Insight("平均蛋白质 ${avgProtein.toInt()}g，低于目标 ${target.proteinGrams.toInt()}g，可多些蛋、奶、豆制品或瘦肉。", Tone.INFO))
        }
        val highSodiumDays = recorded.count { it.sodiumMg > 2000.0 }
        if (highSodiumDays > 0) {
            out.add(Insight("有 $highSodiumDays 天钠偏高（超过 2000mg），留意外卖和重口味汤汁。", Tone.WARN))
        }
        return out
    }
}
