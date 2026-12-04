package com.nutrilens.app.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 扫描记录的两种分组。记录页按自然日分（[groupByDay]）：日常一次只扫一件，按次分组会全是单件组。
 * 咨询侧要引用「某一次扫描」，按时间簇分（[group]）：相邻两条间隔不超过 [GAP_MS] 就算同一次
 * （例如一次逛超市连续扫了一堆），跨天一定拆开。
 */
object ScanSessions {

    const val GAP_MS = 45 * 60 * 1000L

    data class Session(val items: List<HistoryEntity>) {
        val start: Long get() = items.minOf { it.createdAt }
        val end: Long get() = items.maxOf { it.createdAt }
        val key: Long get() = items.first().id
        val bad: Int get() = items.count { it.verdictLevel == "bad" }
        val warn: Int get() = items.count { it.verdictLevel == "warn" }
        val good: Int get() = items.count { it.verdictLevel == "good" }
    }

    /** 一个自然日内的记录；[key] 形如 20261204，当天新增记录时保持不变，用来记住展开状态。 */
    data class Day(val key: Long, val items: List<HistoryEntity>)

    /** @param items 任意顺序；返回按日期倒序的分组，组内按时间倒序。 */
    fun groupByDay(items: List<HistoryEntity>, zone: TimeZone = TimeZone.getDefault()): List<Day> =
        items.sortedByDescending { it.createdAt }
            .groupBy { dayKey(it.createdAt, zone) }
            .map { (key, list) -> Day(key, list) }

    /** 日分组标题：今天 / 昨天 / 11月2日 周一；跨年带年份。 */
    fun dayTitle(day: Day, now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): String {
        val yesterday = Calendar.getInstance(zone).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -1) }
        return when (day.key) {
            dayKey(now, zone) -> "今天"
            dayKey(yesterday.timeInMillis, zone) -> "昨天"
            else -> SimpleDateFormat(
                if (day.key / 10_000 == dayKey(now, zone) / 10_000) "M月d日 EEE" else "yyyy年M月d日 EEE", Locale.CHINA
            ).apply { timeZone = zone }.format(Date(day.items.first().createdAt))
        }
    }

    /** 件数与各结论的数量，结论用词与卡片徽标一致；需要留意的排在前面。 */
    fun daySummary(items: List<HistoryEntity>): String {
        val levelOrder = listOf("bad", "warn", "good")
        val counts = items
            .sortedBy { levelOrder.indexOf(it.verdictLevel).let { i -> if (i < 0) levelOrder.size else i } }
            .map { displayVerdictTitle(it.verdictTitle) }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
        return (listOf("${items.size} 件") + counts.map { (title, n) -> "$title $n" }).joinToString(" · ")
    }

    /**
     * 记录卡片的摘要行。营养记录只列读到了数值的项：没标示的项在库里存的是 0，
     * 照样显示会被读成「不含」。一项都没有时退回 [HistoryEntity.subtitle]，可能为空。
     */
    fun cardSummary(item: HistoryEntity): String {
        if (item.isIngredients) return item.subtitle
        val parts = buildList {
            if (item.energyKJ > 0) add("能量 ${item.energyKJ}kJ")
            if (item.sodiumMg > 0) add("钠 ${item.sodiumMg}mg")
            if (item.sugarG > 0) add("糖 ${trimNumber(item.sugarG)}g")
        }
        return parts.joinToString(" · ").ifEmpty { item.subtitle }
    }

    private fun trimNumber(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)

    /** 记录页「AI 点评」的提问：按天点评，写明是哪天、几件和记录编号。[items] 不能为空。 */
    fun dayReviewQuestion(
        items: List<HistoryEntity>,
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): String {
        val day = groupByDay(items, zone).first()
        val ids = items.sortedBy { it.createdAt }.joinToString("、") { "#${it.id}" }
        return "帮我点评一下${dayTitle(day, now, zone)}扫的 ${items.size} 件食品（记录 $ids）：哪些可以常吃、哪些要少吃，整体搭配怎么样？"
    }

    private val trailingEmoji = Regex("[\\s\\p{So}\\x{FE0F}\\x{200D}\\x{1F3FB}-\\x{1F3FF}]+$")

    /** 旧记录保存的结论标题可能带末尾表情，显示时去掉，让新旧记录一致。 */
    fun displayVerdictTitle(title: String): String = title.replace(trailingEmoji, "")

    fun displayName(item: HistoryEntity): String =
        item.title.ifBlank { if (item.isIngredients) "配料表" else "食品" }

    /** 按卡片上显示的名称过滤，不区分大小写；关键字为空时原样返回。 */
    fun filterByName(items: List<HistoryEntity>, query: String): List<HistoryEntity> {
        val q = query.trim()
        return if (q.isEmpty()) items else items.filter { displayName(it).contains(q, ignoreCase = true) }
    }

    private fun dayKey(t: Long, zone: TimeZone): Long {
        val c = Calendar.getInstance(zone).apply { timeInMillis = t }
        return c.get(Calendar.YEAR) * 10_000L + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** @param items 任意顺序；返回按时间倒序的分组，组内也是倒序。 */
    fun group(items: List<HistoryEntity>, gapMs: Long = GAP_MS): List<Session> {
        val sorted = items.sortedByDescending { it.createdAt }
        val out = mutableListOf<Session>()
        var cur = mutableListOf<HistoryEntity>()
        for (h in sorted) {
            val prev = cur.lastOrNull()
            if (prev != null && (prev.createdAt - h.createdAt > gapMs || !sameDay(prev.createdAt, h.createdAt))) {
                out += Session(cur); cur = mutableListOf()
            }
            cur += h
        }
        if (cur.isNotEmpty()) out += Session(cur)
        return out
    }

    /** 分组标题：今天 / 昨天 / 11月2日 周日 + 时间段。 */
    fun title(s: Session, now: Long = System.currentTimeMillis()): String {
        val day = when {
            sameDay(s.start, now) -> "今天"
            sameDay(s.start, now - 86_400_000L) -> "昨天"
            else -> SimpleDateFormat(
                if (year(s.start) == year(now)) "M月d日 EEE" else "yyyy年M月d日 EEE", Locale.CHINA
            ).format(Date(s.start))
        }
        val t = SimpleDateFormat("HH:mm", Locale.CHINA)
        val range = if (s.end - s.start < 60_000) t.format(Date(s.start)) else "${t.format(Date(s.start))}–${t.format(Date(s.end))}"
        return "$day $range"
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    private fun year(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.YEAR)
}
