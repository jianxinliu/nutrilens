package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealWeekStatsTest {

    private fun nowNoon(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 12)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun at(now: Long, daysAgo: Int, hour: Int = 12): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.add(Calendar.DAY_OF_MONTH, -daysAgo)
        c.set(Calendar.HOUR_OF_DAY, hour)
        return c.timeInMillis
    }

    private fun meal(
        id: Long,
        eatenAt: Long,
        foods: List<MealFoodEntry>,
        type: String = "午餐",
        kcal: Double? = null,
        protein: Double? = null
    ) = MealEntity(
        id = id,
        eatenAt = eatenAt,
        mealType = type,
        itemsJson = MealItemsCodec.encode(foods, ""),
        kcalMid = kcal,
        proteinG = protein,
        source = "ai",
        createdAt = eatenAt
    )

    private fun todayAt(hour: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun byDayReturnsSevenDaysIncludingTodayAscending() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(MealFoodEntry("米饭", "主食"))),
            meal(2, at(now, 0), listOf(MealFoodEntry("青菜", "蔬菜"))),
            meal(3, at(now, 6), listOf(MealFoodEntry("鸡蛋", "蛋白质")))
        )

        val days = MealWeekStats.byDay(meals, now)

        assertEquals(7, days.size)
        assertEquals(days.map { it.dateKey }, days.map { it.dateKey }.sorted())
        assertEquals(2, days.last().mealCount)                 // 今天
        assertEquals(listOf("米饭", "青菜"), days.last().foods.map { it.name })
        assertEquals(1, days.first().mealCount)                // 6 天前
        assertEquals("鸡蛋", days.first().foods.single().name)
        assertTrue(days.subList(1, 6).all { it.mealCount == 0 })
    }

    @Test
    fun insightsWithNoRecordsIsInfo() {
        val insights = MealWeekStats.insights(MealWeekStats.byDay(emptyList(), nowNoon()))

        assertEquals(1, insights.size)
        assertEquals(MealWeekStats.Tone.INFO, insights.single().tone)
    }

    @Test
    fun missingVegetableAndProteinWarnWhenThreeOrMoreDays() {
        val now = nowNoon()
        // 过去的日子要记满两顿正餐才算完整，否则缺蔬菜、缺蛋白不计入。
        val meals = (0..2).flatMap { d ->
            listOf(
                meal((d * 2 + 1).toLong(), at(now, d, 8), listOf(MealFoodEntry("米饭", "主食")), type = "早餐"),
                meal((d * 2 + 2).toLong(), at(now, d), listOf(MealFoodEntry("米饭", "主食")))
            )
        }

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("蔬菜") })
        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("蛋白") })
    }

    @Test
    fun balancedWeekHasNoVegOrProteinWarning() {
        val now = nowNoon()
        val meals = (0..2).map { d ->
            meal(
                (d + 1).toLong(),
                at(now, d),
                listOf(
                    MealFoodEntry("米饭", "主食"),
                    MealFoodEntry("青菜", "蔬菜"),
                    MealFoodEntry("鸡蛋", "蛋白质"),
                    MealFoodEntry("清蒸鱼", "蛋白质")
                )
            )
        }

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.none { it.text.contains("没吃到蔬菜") })
        assertTrue(insights.none { it.text.contains("蛋白来源不足") })
    }

    @Test
    fun fewRecordedDaysGiveInfoCountHint() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(
                MealFoodEntry("米饭", "主食"),
                MealFoodEntry("青菜", "蔬菜"),
                MealFoodEntry("鸡蛋", "蛋白质")
            ))
        )

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.any { it.tone == MealWeekStats.Tone.INFO && it.text.contains("只记录了 1 天") })
    }

    @Test
    fun weekReportDedupsFoodKindsAcrossDays() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"))),
            meal(2, at(now, 1), listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("苹果", "水果")))
        )
        val report = MealWeekStats.weekReport(MealWeekStats.byDay(meals, now))
        assertEquals(2, report.recordedDays)
        assertEquals(3, report.totalFoodKinds)
        assertTrue(report.summary.isNotBlank())
    }

    @Test
    fun incompletePastDaysAreLeftOutOfStructureInsights() {
        val now = nowNoon()
        val meals = (1..3).map { d -> meal(d.toLong(), at(now, d), listOf(MealFoodEntry("米饭", "主食"))) }

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.any { it.text.contains("3 天记录不全") })
        assertTrue(insights.none { it.text.contains("没吃到蔬菜") })
        assertTrue(insights.none { it.text.contains("蛋白来源不足") })
    }

    @Test
    fun dailyAverageCountsOnlyCompleteDays() {
        // 完整一天 1693 kcal，只记了早餐的一天 554 kcal：两天一起平均是 (1693+554)/2=1124，日均应只按完整的那天算。
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 2, 8), listOf(MealFoodEntry("燕麦", "主食")), "早餐", kcal = 400.0, protein = 15.0),
            meal(2, at(now, 2, 12), listOf(MealFoodEntry("米饭", "主食")), "午餐", kcal = 700.0, protein = 30.0),
            meal(3, at(now, 2, 19), listOf(MealFoodEntry("面条", "主食")), "晚餐", kcal = 593.0, protein = 25.0),
            meal(4, at(now, 1, 8), listOf(MealFoodEntry("包子", "主食")), "早餐", kcal = 554.0, protein = 12.0),
            // 今天中午才吃了两顿，还没过完，也不计入。
            meal(5, at(now, 0, 8), listOf(MealFoodEntry("鸡蛋", "蛋白质")), "早餐", kcal = 300.0, protein = 20.0),
            meal(6, at(now, 0, 11), listOf(MealFoodEntry("米饭", "主食")), "午餐", kcal = 500.0, protein = 20.0)
        )

        val intake = MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now))!!

        assertEquals(1693, intake.avgKcal)
        assertEquals(70, intake.avgProtein)
        assertEquals(1, intake.completeDays)
    }

    @Test
    fun dailyAverageIsNullWhenNoCompleteDay() {
        val now = nowNoon()
        val meals = listOf(meal(1, at(now, 1, 8), listOf(MealFoodEntry("包子", "主食")), "早餐", kcal = 554.0, protein = 12.0))

        val intake = MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now))!!

        assertEquals(null, intake.avgKcal)
        assertEquals(null, intake.avgProtein)
        assertEquals(0, intake.completeDays)
    }

    @Test
    fun weekIntakeIsNullWithoutAnyEstimate() {
        val now = nowNoon()
        val meals = listOf(meal(1, at(now, 1), listOf(MealFoodEntry("米饭", "主食"))))
        assertEquals(null, MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now)))
    }

    @Test
    fun todayCountsAsCompleteOnlyAfterAllMealTimesPassed() {
        val meals = listOf(
            meal(1, todayAt(8), listOf(MealFoodEntry("鸡蛋", "蛋白质")), "早餐", kcal = 300.0, protein = 20.0),
            meal(2, todayAt(12), listOf(MealFoodEntry("米饭", "主食")), "午餐", kcal = 600.0, protein = 20.0)
        )
        assertEquals(false, MealWeekStats.byDay(meals, todayAt(15)).last().completeRecord)
        val evening = MealWeekStats.byDay(meals, todayAt(22))
        assertEquals(true, evening.last().completeRecord)
        assertEquals(900, MealWeekStats.weekIntake(evening)!!.avgKcal)
    }

    private fun twoMainMeals(firstId: Long, now: Long, daysAgo: Int) = listOf(
        meal(firstId, at(now, daysAgo, 8), listOf(MealFoodEntry("燕麦", "主食")), "早餐"),
        meal(firstId + 1, at(now, daysAgo, 12), listOf(MealFoodEntry("米饭", "主食")), "午餐")
    )

    private fun waterOf(day: MealWeekStats.DayDetail) =
        day.report.dimensions.first { it.id == DietQuality.ID_WATER }

    @Test
    fun waterIsCountedOnTheDayItWasLogged() {
        val now = nowNoon()
        val meals = twoMainMeals(1, now, daysAgo = 1) + twoMainMeals(3, now, daysAgo = 2)
        val waters = listOf(
            WaterEntity(at = at(now, 1, 9), ml = 800),
            WaterEntity(at = at(now, 1, 15), ml = 800),
            WaterEntity(at = at(now, 3, 9), ml = 500)
        )

        val days = MealWeekStats.byDay(meals, now, waters = waters)

        assertEquals(DietStatus.GOOD, waterOf(days[5]).status)
        assertEquals("这天饮水约 1600 ml。", waterOf(days[5]).detail)
        assertEquals("这天没有饮水记录。", waterOf(days[4]).detail)
        // 只记了水、没记餐的一天仍按没有记录处理。
        assertEquals(0, days[3].mealCount)
        assertTrue(days[3].report.dimensions.none { it.id == DietQuality.ID_WATER })
    }

    @Test
    fun withoutWaterEntriesEveryDayHasNoWaterRecord() {
        val now = nowNoon()
        val days = MealWeekStats.byDay(twoMainMeals(1, now, daysAgo = 1), now)
        assertEquals(DietStatus.INFO, waterOf(days[5]).status)
        assertEquals("这天没有饮水记录。", waterOf(days[5]).detail)
    }

    @Test
    fun fewLoggedCupsOnAPastDayAreNotJudgedAsAShortfall() {
        val now = nowNoon()
        val meals = twoMainMeals(1, now, daysAgo = 1) +
            meal(3, at(now, 2, 8), listOf(MealFoodEntry("包子", "主食")), "早餐")
        val waters = listOf(WaterEntity(at = at(now, 1, 9), ml = 300), WaterEntity(at = at(now, 2, 9), ml = 300))

        val days = MealWeekStats.byDay(meals, now, waters = waters)

        // 记全的一天和记录不全的一天都一样：水记得少多半是没记全，不判「需补」。
        assertEquals(DietStatus.INFO, waterOf(days[5]).status)
        assertEquals("这天只记了约 300 ml 饮水，可能没记全。", waterOf(days[5]).detail)
        assertEquals(DietStatus.INFO, waterOf(days[4]).status)
    }

    @Test
    fun weekReportReportsIncompleteDays() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 1, 8), listOf(MealFoodEntry("包子", "主食")), "早餐"),
            meal(2, at(now, 2, 8), listOf(MealFoodEntry("燕麦", "主食")), "早餐"),
            meal(3, at(now, 2, 12), listOf(MealFoodEntry("米饭", "主食")), "午餐")
        )
        val report = MealWeekStats.weekReport(MealWeekStats.byDay(meals, now))
        assertEquals(2, report.recordedDays)
        assertEquals(1, report.incompleteDays)
    }

    @Test
    fun consecutiveEmptyDaysCollapseIntoOneSegment() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 5), listOf(MealFoodEntry("米饭", "主食"))),
            meal(2, at(now, 1), listOf(MealFoodEntry("米饭", "主食")))
        )
        val days = MealWeekStats.byDay(meals, now)

        val segments = MealWeekStats.daySegments(days)

        // 6 天前空 → 5 天前有 → 4~2 天前空 → 昨天有 → 今天空
        assertEquals(5, segments.size)
        assertTrue(segments[0] is MealWeekStats.DaySegment.Empty)
        assertTrue(segments[1] is MealWeekStats.DaySegment.Recorded)
        val gap = segments[2] as MealWeekStats.DaySegment.Empty
        assertEquals(3, gap.days.size)
        assertEquals("${days[2].label}–${days[4].label}", gap.label)
        assertTrue(segments[3] is MealWeekStats.DaySegment.Recorded)
        assertEquals(days[6].label, (segments[4] as MealWeekStats.DaySegment.Empty).label)
    }

    @Test
    fun foldedGoodLabelDependsOnWhetherOthersAreShown() {
        assertEquals("另有 4 项良好", MealWeekStats.foldedGoodLabel(notableCount = 6, goodCount = 4))
        assertEquals("10 项都良好", MealWeekStats.foldedGoodLabel(notableCount = 0, goodCount = 10))
    }
}
