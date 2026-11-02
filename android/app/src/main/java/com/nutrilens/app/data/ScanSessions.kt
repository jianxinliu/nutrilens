package com.nutrilens.app.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 把扫描记录按时间簇分组：相邻两条间隔不超过 [GAP_MS] 就算同一次（例如一次逛超市连续扫了一堆）。
 * 跨天一定拆开。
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
