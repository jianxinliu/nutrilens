package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MealDietQueryTest {

    private val zone: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private fun dayStart(y: Int, m: Int, d: Int): Long =
        Calendar.getInstance(zone).apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun meal(id: Long, type: String, eatenAt: Long, vararg foods: MealFoodEntry) = MealEntity(
        id = id,
        eatenAt = eatenAt,
        mealType = type,
        itemsJson = MealItemsCodec.encode(foods.toList(), ""),
        source = "ai",
        createdAt = eatenAt
    )

    @Test
    fun resolve_defaultsToToday() {
        val now = dayStart(2026, 11, 6) + 12 * 3600_000L
        val r = MealDietQuery.resolve(now = now, zone = zone) as MealDietQuery.ResolveResult.Ok
        assertEquals(listOf("2026-11-06"), r.window.dayKeys)
        assertEquals("2026-11-06", r.window.label)
        assertTrue(r.window.isSingleDay)
    }

    @Test
    fun resolve_dateSingleDay() {
        val r = MealDietQuery.resolve(date = "2026-11-01", zone = zone) as MealDietQuery.ResolveResult.Ok
        assertEquals(listOf("2026-11-01"), r.window.dayKeys)
        assertEquals(dayStart(2026, 11, 1), r.window.startInclusive)
        assertEquals(dayStart(2026, 11, 2), r.window.endExclusive)
    }

    @Test
    fun resolve_daysIncludesToday() {
        val now = dayStart(2026, 11, 6) + 8 * 3600_000L
        val r = MealDietQuery.resolve(days = 7, now = now, zone = zone) as MealDietQuery.ResolveResult.Ok
        assertEquals(7, r.window.dayKeys.size)
        assertEquals("2026-10-31", r.window.dayKeys.first())
        assertEquals("2026-11-06", r.window.dayKeys.last())
        assertTrue(r.window.label.contains("近 7 天"))
    }

    @Test
    fun resolve_fromToPreferOverDate() {
        val r = MealDietQuery.resolve(
            date = "2026-11-06",
            from = "2026-11-01",
            to = "2026-11-03",
            zone = zone
        ) as MealDietQuery.ResolveResult.Ok
        assertEquals(listOf("2026-11-01", "2026-11-02", "2026-11-03"), r.window.dayKeys)
    }

    @Test
    fun resolve_rejectsBadRange() {
        val missing = MealDietQuery.resolve(from = "2026-11-01", zone = zone) as MealDietQuery.ResolveResult.Err
        assertTrue(missing.message.contains("成对"))
        val inverted = MealDietQuery.resolve(from = "2026-11-05", to = "2026-11-01", zone = zone)
            as MealDietQuery.ResolveResult.Err
        assertTrue(inverted.message.contains("早于"))
        val badDays = MealDietQuery.resolve(days = 0, zone = zone) as MealDietQuery.ResolveResult.Err
        assertTrue(badDays.message.contains("1–31"))
    }

    @Test
    fun formatList_groupsByDayWithWater() {
        val w = (MealDietQuery.resolve(from = "2026-11-05", to = "2026-11-06", zone = zone)
            as MealDietQuery.ResolveResult.Ok).window
        val meals = listOf(
            meal(1, "午餐", dayStart(2026, 11, 5) + 12 * 3600_000L, MealFoodEntry("米饭", "主食")),
            meal(2, "早餐", dayStart(2026, 11, 6) + 8 * 3600_000L, MealFoodEntry("牛奶", "奶饮"))
        )
        val water = mapOf("2026-11-05" to 500)
        val text = MealDietQuery.formatList(w, meals, water)
        assertTrue(text.contains("【餐食列表"))
        assertTrue(text.contains("共 2 餐"))
        assertTrue(text.contains("— 2026-11-05 —"))
        assertTrue(text.contains("#1"))
        assertTrue(text.contains("米饭（主食）"))
        assertTrue(text.contains("饮水约 500 ml"))
        assertTrue(text.contains("— 2026-11-06 —"))
        assertTrue(text.contains("牛奶（奶饮）"))
    }

    @Test
    fun formatDiet_multiDayIncludesWeekSummary() {
        val now = dayStart(2026, 11, 6) + 10 * 3600_000L
        val w = (MealDietQuery.resolve(days = 3, now = now, zone = zone)
            as MealDietQuery.ResolveResult.Ok).window
        val meals = listOf(
            meal(
                1, "午餐", dayStart(2026, 11, 5) + 12 * 3600_000L,
                MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"), MealFoodEntry("鸡蛋", "蛋白质")
            ),
            meal(
                2, "晚餐", dayStart(2026, 11, 6) + 18 * 3600_000L,
                MealFoodEntry("面条", "主食"), MealFoodEntry("苹果", "水果")
            )
        )
        val text = MealDietQuery.formatDiet(w, meals)
        assertTrue(text.contains("【膳食结构"))
        assertTrue(text.contains("有记录"))
        assertTrue(text.contains("分日："))
        assertTrue(text.contains("2026-11-05"))
        assertTrue(text.contains("2026-11-06"))
    }

    @Test
    fun waterMlByDay_sumsPerDay() {
        val entries = listOf(
            WaterEntity(id = 1, at = dayStart(2026, 11, 6) + 9 * 3600_000L, ml = 250),
            WaterEntity(id = 2, at = dayStart(2026, 11, 6) + 15 * 3600_000L, ml = 300),
            WaterEntity(id = 3, at = dayStart(2026, 11, 5) + 10 * 3600_000L, ml = 200)
        )
        val map = MealDietQuery.waterMlByDay(entries, zone)
        assertEquals(550, map["2026-11-06"])
        assertEquals(200, map["2026-11-05"])
    }
}
