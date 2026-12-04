package com.nutrilens.app.ui.screens

import com.nutrilens.app.vm.MealDraft
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

private const val DAY_MILLIS = 86_400_000L

/**
 * 草稿内容指纹，进页面时记一份，离开前对比。
 * 用字符串是为了能随界面状态一起保存：界面重建后草稿还在 ViewModel 里，
 * 基准如果重新取一次，已有的改动会被当成没改。
 * 体感是多选集合，先排序，取消再选回不算改动。
 */
internal fun mealDraftFingerprint(draft: MealDraft): String =
    draft.copy(journal = draft.journal.copy(feelings = draft.journal.feelings.toSortedSet())).toString()

/** [pendingInput] 表示输入框里还有没写进草稿的内容（待添加的食物名、改到一半的名称）。 */
internal fun hasUnsavedMealChanges(baseline: String, draft: MealDraft, pendingInput: Boolean): Boolean =
    pendingInput || mealDraftFingerprint(draft) != baseline

/** [millis] 在 [zone] 里的日期，表示成该日期的 UTC 零点（Material3 日期选择器用的口径）。 */
internal fun localDateAsUtcMillis(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
    val local = GregorianCalendar(zone).apply { timeInMillis = millis }
    return GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** 按日历日期算 [target] 相对 [now] 差几天（昨天为 -1），不受夏令时影响。 */
internal fun mealDayOffset(target: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): Int =
    ((localDateAsUtcMillis(target, zone) - localDateAsUtcMillis(now, zone)) / DAY_MILLIS).toInt()

/**
 * 把用餐时间挪到 [utcDate]（该日期的 UTC 零点）那一天，时分秒不变，结果不晚于 [now]。
 * 日期没变时原样返回，重复点同一天不会产生改动。
 */
internal fun moveMealToDate(
    current: Long,
    utcDate: Long,
    now: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long {
    if (localDateAsUtcMillis(current, zone) == utcDate) return current
    val date = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDate }
    val moved = GregorianCalendar(zone).apply {
        timeInMillis = current
        set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
    return minOf(moved, now)
}

/** 挪到相对今天 [offsetDays] 天的日期。 */
internal fun moveMealByDayOffset(
    current: Long,
    offsetDays: Int,
    now: Long,
    zone: TimeZone = TimeZone.getDefault()
): Long = moveMealToDate(current, localDateAsUtcMillis(now, zone) + offsetDays * DAY_MILLIS, now, zone)

/** 超出快捷选项的日期标签；跨年时带上年份，避免认错。 */
internal fun mealDateLabel(millis: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): String {
    val date = GregorianCalendar(zone).apply { timeInMillis = millis }
    val thisYear = GregorianCalendar(zone).apply { timeInMillis = now }.get(Calendar.YEAR)
    val monthDay = "${date.get(Calendar.MONTH) + 1}月${date.get(Calendar.DAY_OF_MONTH)}日"
    return if (date.get(Calendar.YEAR) == thisYear) monthDay else "${date.get(Calendar.YEAR)}年$monthDay"
}
