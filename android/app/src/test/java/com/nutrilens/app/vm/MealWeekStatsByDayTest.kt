package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealWeekStatsByDayTest {

    private val now = 1_700_000_000_000L

    private fun meal(id: Long, at: Long, food: String = "米饭", category: String = "主食") = MealEntity(
        id = id,
        eatenAt = at,
        mealType = "午餐",
        itemsJson = MealItemsCodec.encode(listOf(MealFoodEntry(food, category)), ""),
        source = "ai",
        createdAt = at
    )

    @Test
    fun byDayReturnsSevenAscendingDaysWithAggregates() {
        val days = MealWeekStats.byDay(
            listOf(
                meal(1, now),
                meal(2, now - 60_000, "青菜", "蔬菜"),
                meal(3, now - 24 * 3_600_000L, "鸡蛋", "蛋白质")
            ),
            now
        )

        assertEquals(7, days.size)
        assertEquals(days.map { it.dateKey }, days.map { it.dateKey }.sorted())
        assertEquals(2, days.last().mealCount)                       // 今天
        // 同一天内按 eatenAt 升序，now-60s 的青菜排在 now 的米饭之前
        assertEquals(listOf("青菜", "米饭"), days.last().foods.map { it.name })
        assertEquals(1, days[5].mealCount)                          // 昨天
        assertTrue(days.take(5).all { it.mealCount == 0 })
    }

    @Test
    fun emptyInputStillReturnsSevenEmptyDays() {
        val days = MealWeekStats.byDay(emptyList(), now)

        assertEquals(7, days.size)
        assertTrue(days.all { it.mealCount == 0 && it.foods.isEmpty() })
    }

    @Test
    fun dayBoundaryRespectsLocalMidnight() {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val midnight = cal.timeInMillis

        val days = MealWeekStats.byDay(
            listOf(meal(1, midnight + 1), meal(2, midnight - 1, "鸡蛋", "蛋白质")),
            now
        )

        assertEquals(1, days.last().mealCount)      // 今天 00:00 之后
        assertEquals(1, days[5].mealCount)          // 昨天 23:59:59.999
        assertEquals("米饭", days.last().foods.single().name)
        assertEquals("鸡蛋", days[5].foods.single().name)
    }
}
