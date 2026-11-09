package com.nutrilens.engine

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 以「现在几点」为输入的一天餐次时钟。
 *
 * 只回答两件事：现在处于一天里的哪个时段；哪些正餐已经过了惯常用餐时间。
 * 用于在「今天还没过完」时，避免把还没到时间的餐次当成漏餐，也避免在错误时段
 * 提醒与定时服用相关的饮食安排。不含任何营养、热量或份量含义。
 */
object MealClock {

    const val BREAKFAST = "早餐"
    const val LUNCH = "午餐"
    const val DINNER = "晚餐"

    /** 一天里的时段。[key] 稳定，可用于缓存签名；[label] 面向界面与提示词。 */
    data class Phase(
        val key: String,
        val label: String,
        /** 已经过了惯常用餐时间的正餐；只有这些缺失才算漏餐。 */
        val dueMainMeals: List<String>,
        /** 还没过惯常用餐时间的正餐（可能正在进行或还没开始）；评价当天时不能算作漏餐。 */
        val upcomingMainMeals: List<String>
    )

    /** 早、午、晚餐「时间已经过去」的小时（含）。数值取常见用餐时段的结束时刻。 */
    private const val BREAKFAST_DUE_HOUR = 10
    private const val LUNCH_DUE_HOUR = 14
    private const val DINNER_DUE_HOUR = 21

    fun phaseOf(now: Long): Phase {
        val hour = hourOf(now)
        val due = buildList {
            if (hour >= BREAKFAST_DUE_HOUR) add(BREAKFAST)
            if (hour >= LUNCH_DUE_HOUR) add(LUNCH)
            if (hour >= DINNER_DUE_HOUR) add(DINNER)
        }
        // 时段切换点与「这一餐到点」对齐（10/14/21 点），避免出现过点后缓存里仍写着「还没到时间」。
        val (key, label) = when (hour) {
            in 5..9 -> "breakfast" to BREAKFAST
            in 10..11 -> "morning" to "上午"
            in 12..13 -> "lunch" to LUNCH
            in 14..17 -> "afternoon" to "下午"
            in 18..20 -> "dinner" to DINNER
            in 21..23 -> "evening" to "晚上"
            else -> "late_night" to "深夜"
        }
        return Phase(key, label, due, listOf(BREAKFAST, LUNCH, DINNER).filter { it !in due })
    }

    /** 「HH:mm」形式，供界面和提示词显示当前时刻。 */
    fun timeLabel(now: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))

    private fun hourOf(now: Long): Int =
        Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
}
