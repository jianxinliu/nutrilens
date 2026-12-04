package com.nutrilens.app.ui.screens

import com.nutrilens.app.vm.MealDraft
import com.nutrilens.app.vm.MealFoodEntry
import com.nutrilens.app.vm.MealJournalMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

class MealConfirmLogicTest {
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(
        y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0, sec: Int = 0,
        zone: TimeZone = shanghai
    ): Long = GregorianCalendar(zone).apply {
        clear()
        set(y, m - 1, d, h, min, sec)
    }.timeInMillis

    private fun day(y: Int, m: Int, d: Int) = at(y, m, d, zone = utc)

    private val draft = MealDraft(
        imagePath = null,
        foods = listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("洋葱", "蔬菜")),
        mealType = "午餐",
        mealTime = at(2026, 12, 1, 12, 30),
        journal = MealJournalMeta(feelings = linkedSetOf("犯困", "口渴"))
    )
    private val baseline = mealDraftFingerprint(draft)

    @Test
    fun unchangedDraftHasNoUnsavedChanges() {
        assertFalse(hasUnsavedMealChanges(baseline, draft.copy(), pendingInput = false))
    }

    @Test
    fun editsAreDetected() {
        listOf(
            draft.copy(mealType = "晚餐"),
            draft.copy(mealTime = draft.mealTime + 60_000),
            draft.copy(foods = draft.foods.drop(1)),
            draft.copy(foods = draft.foods.map { it.copy(grams = 150.0) }),
            draft.copy(journal = draft.journal.copy(note = "聚餐"))
        ).forEach { assertTrue(hasUnsavedMealChanges(baseline, it, pendingInput = false)) }
    }

    @Test
    fun pendingInputCountsAsChange() {
        assertTrue(hasUnsavedMealChanges(baseline, draft, pendingInput = true))
    }

    @Test
    fun feelingOrderIsNotAChange() {
        val reordered = draft.copy(journal = draft.journal.copy(feelings = linkedSetOf("口渴", "犯困")))
        assertFalse(hasUnsavedMealChanges(baseline, reordered, pendingInput = false))
    }

    @Test
    fun dayOffsetUsesCalendarDates() {
        val now = at(2027, 1, 1, 0, 10)
        assertEquals(0, mealDayOffset(at(2027, 1, 1, 23, 0), now, shanghai))
        assertEquals(-1, mealDayOffset(at(2026, 12, 31, 23, 50), now, shanghai))
        assertEquals(-31, mealDayOffset(at(2026, 12, 1), now, shanghai))
    }

    @Test
    fun dayOffsetIsStableAcrossDaylightSavingChange() {
        val ny = TimeZone.getTimeZone("America/New_York")
        // 2026-03-08 起夏令时，这一天只有 23 小时
        val now = at(2026, 3, 9, zone = ny)
        assertEquals(-1, mealDayOffset(at(2026, 3, 8, zone = ny), now, ny))
        assertEquals(
            at(2026, 3, 7, 8, 0, zone = ny),
            moveMealToDate(at(2026, 3, 9, 8, 0, zone = ny), day(2026, 3, 7), at(2026, 3, 10, zone = ny), ny)
        )
    }

    @Test
    fun movingKeepsTimeAcrossMonthAndYear() {
        val now = at(2027, 1, 5, 20, 0)
        val current = at(2027, 1, 2, 7, 45, 12)
        assertEquals(at(2026, 12, 30, 7, 45, 12), moveMealToDate(current, day(2026, 12, 30), now, shanghai))
        assertEquals(
            at(2026, 11, 30, 19, 5),
            moveMealToDate(at(2026, 12, 1, 19, 5), day(2026, 11, 30), now, shanghai)
        )
    }

    @Test
    fun pickerDateIsReadInTheGivenZone() {
        // 上海 12 月 2 日 01:00 在 UTC 还是 12 月 1 日
        val early = at(2026, 12, 2, 1, 0)
        assertEquals(day(2026, 12, 2), localDateAsUtcMillis(early, shanghai))
        assertEquals(day(2026, 12, 1), localDateAsUtcMillis(early, utc))
        val la = TimeZone.getTimeZone("America/Los_Angeles")
        assertEquals(
            at(2026, 11, 20, 1, 0, zone = la),
            moveMealToDate(at(2026, 12, 2, 1, 0, zone = la), day(2026, 11, 20), at(2026, 12, 4, zone = la), la)
        )
    }

    @Test
    fun sameDateReturnsOriginalValue() {
        val current = at(2026, 12, 4, 8, 30, 27) + 123
        assertEquals(current, moveMealByDayOffset(current, 0, at(2026, 12, 4, 21, 0), shanghai))
    }

    @Test
    fun quickOptionsAreRelativeToToday() {
        val now = at(2027, 1, 1, 21, 0)
        val older = at(2026, 11, 20, 8, 30)
        assertEquals(at(2027, 1, 1, 8, 30), moveMealByDayOffset(older, 0, now, shanghai))
        assertEquals(at(2026, 12, 31, 8, 30), moveMealByDayOffset(older, -1, now, shanghai))
        assertEquals(at(2026, 12, 30, 8, 30), moveMealByDayOffset(older, -2, now, shanghai))
    }

    @Test
    fun movedTimeNeverExceedsNow() {
        val now = at(2026, 12, 4, 9, 0)
        assertEquals(now, moveMealByDayOffset(at(2026, 12, 3, 23, 0), 0, now, shanghai))
    }

    @Test
    fun dateLabelShowsYearOnlyWhenDifferent() {
        val now = at(2027, 1, 5)
        assertEquals("1月2日", mealDateLabel(at(2027, 1, 2), now, shanghai))
        assertEquals("2026年11月30日", mealDateLabel(at(2026, 11, 30), now, shanghai))
    }
}
