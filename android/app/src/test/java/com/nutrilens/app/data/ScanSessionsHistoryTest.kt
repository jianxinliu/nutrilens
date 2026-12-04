package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** 记录页用到的按天分组、搜索过滤与结论标题显示。 */
class ScanSessionsHistoryTest {

    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(shanghai).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }.timeInMillis

    private fun item(
        id: Long,
        createdAt: Long,
        title: String = "食品$id",
        level: String = "good",
        verdict: String = "比较均衡",
        kind: String = HistoryEntity.KIND_NUTRITION
    ) = HistoryEntity(
        id = id, createdAt = createdAt, title = title, rawText = "", verdictLevel = level,
        verdictTitle = verdict, verdictSummary = "", energyKJ = 0, sodiumMg = 0, sugarG = 0.0, kind = kind
    )

    @Test
    fun emptyListHasNoDays() {
        assertTrue(ScanSessions.groupByDay(emptyList(), shanghai).isEmpty())
    }

    @Test
    fun sameDayItemsShareOneGroupHoweverFarApart() {
        val days = ScanSessions.groupByDay(
            listOf(item(1, at(2026, 12, 4, 8)), item(2, at(2026, 12, 4, 21))), shanghai
        )
        assertEquals(1, days.size)
        assertEquals(20261204L, days[0].key)
        assertEquals(listOf(2L, 1L), days[0].items.map { it.id })
    }

    @Test
    fun crossingMidnightSplitsAndNewestDayComesFirst() {
        val items = listOf(item(1, at(2026, 12, 3, 23, 59)), item(2, at(2026, 12, 4, 0, 1)))
        val days = ScanSessions.groupByDay(items, shanghai)
        assertEquals(listOf(20261204L, 20261203L), days.map { it.key })
        // 同样两条记录在 UTC 下落在同一天
        assertEquals(1, ScanSessions.groupByDay(items, TimeZone.getTimeZone("UTC")).size)
    }

    @Test
    fun dayTitleUsesRelativeNamesThenDate() {
        val now = at(2026, 12, 4, 12)
        fun title(t: Long) = ScanSessions.dayTitle(
            ScanSessions.groupByDay(listOf(item(1, t)), shanghai).single(), now, shanghai
        )
        assertEquals("今天", title(at(2026, 12, 4, 0, 1)))
        assertEquals("昨天", title(at(2026, 12, 3, 23, 59)))
        assertTrue(title(at(2026, 11, 30, 9)).startsWith("11月30日"))
        assertTrue(title(at(2025, 11, 30, 9)).startsWith("2025年11月30日"))
    }

    @Test
    fun daySummaryUsesCardWordingWithoutEmojiAndPutsConcernsFirst() {
        val t = at(2026, 12, 4, 9)
        val summary = ScanSessions.daySummary(
            listOf(
                item(1, t, verdict = "比较均衡 ✅"),
                item(2, t, verdict = "比较均衡"),
                item(3, t, level = "warn", verdict = "适量就好")
            )
        )
        assertEquals("3 件 · 适量就好 1 · 比较均衡 2", summary)
    }

    @Test
    fun daySummarySkipsBlankVerdicts() {
        assertEquals("1 件", ScanSessions.daySummary(listOf(item(1, 0, verdict = ""))))
    }

    @Test
    fun displayVerdictTitleOnlyStripsTrailingEmoji() {
        assertEquals("比较均衡", ScanSessions.displayVerdictTitle("比较均衡 ✅"))
        assertEquals("比较均衡", ScanSessions.displayVerdictTitle("比较均衡 ⚠️"))
        assertEquals("比较均衡", ScanSessions.displayVerdictTitle("比较均衡👍🏻"))
        assertEquals("适量就好", ScanSessions.displayVerdictTitle("适量就好"))
        assertEquals("含糖 5%", ScanSessions.displayVerdictTitle("含糖 5%"))
    }

    @Test
    fun filterByNameMatchesDisplayedNameIgnoringCase() {
        val items = listOf(
            item(1, 0, title = "Oat 燕麦奶"),
            item(2, 0, title = "苏打饼干"),
            item(3, 0, title = "", kind = HistoryEntity.KIND_INGREDIENTS)
        )
        assertEquals(items, ScanSessions.filterByName(items, "  "))
        assertEquals(listOf(1L), ScanSessions.filterByName(items, " oat ").map { it.id })
        assertEquals(listOf(3L), ScanSessions.filterByName(items, "配料表").map { it.id })
        assertTrue(ScanSessions.filterByName(items, "牛奶糖").isEmpty())
    }

    @Test
    fun cardSummaryListsOnlyValuesThatWereRead() {
        val base = item(1, at(2026, 12, 4, 8))
        assertEquals(
            "能量 2140kJ · 钠 320mg",
            ScanSessions.cardSummary(base.copy(energyKJ = 2140, sodiumMg = 320))
        )
        assertEquals(
            "能量 180kJ · 钠 35mg · 糖 4.5g",
            ScanSessions.cardSummary(base.copy(energyKJ = 180, sodiumMg = 35, sugarG = 4.5))
        )
        assertEquals("糖 12g", ScanSessions.cardSummary(base.copy(sugarG = 12.0)))
    }

    @Test
    fun cardSummaryFallsBackToSubtitleWhenNothingWasRead() {
        val base = item(1, at(2026, 12, 4, 8))
        assertEquals("", ScanSessions.cardSummary(base))
        assertEquals("配料 1 项 · 添加剂 0 种", ScanSessions.cardSummary(base.copy(subtitle = "配料 1 项 · 添加剂 0 种")))
        val ingredients = item(2, at(2026, 12, 4, 9), kind = HistoryEntity.KIND_INGREDIENTS)
            .copy(energyKJ = 900, subtitle = "配料 6 项 · 添加剂 2 种")
        assertEquals("配料 6 项 · 添加剂 2 种", ScanSessions.cardSummary(ingredients))
    }

    @Test
    fun dayReviewQuestionNamesTheDayAndListsRecordsOldestFirst() {
        val now = at(2026, 12, 4, 20)
        val today = ScanSessions.dayReviewQuestion(
            listOf(item(7, at(2026, 12, 4, 18)), item(5, at(2026, 12, 4, 9))), now, shanghai
        )
        assertTrue(today, today.startsWith("帮我点评一下今天扫的 2 件食品（记录 #5、#7）"))
        // 按天点评，不用「这次」的说法：一组里可能是一整天的记录
        assertTrue(today, !today.contains("这次"))

        val earlier = ScanSessions.dayReviewQuestion(listOf(item(3, at(2026, 11, 30, 12))), now, shanghai)
        assertTrue(earlier, earlier.contains("11月30日"))
        assertTrue(earlier, earlier.contains("1 件食品（记录 #3）"))
    }
}
