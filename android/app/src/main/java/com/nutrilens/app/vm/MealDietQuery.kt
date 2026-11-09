package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.SpecialGroup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 餐食查询工具的日期范围解析与文本格式化。
 * 纯本地、无 Context，便于 JVM 单测；不含热量。
 *
 * 参数优先级：`from`+`to` > `date` > `days` > 今天。
 * 日期字符串只认 `yyyy-MM-dd`；`days` 为含今天在内的最近 N 个自然日（1–31）。
 */
internal object MealDietQuery {

    data class Window(
        val startInclusive: Long,
        val endExclusive: Long,
        /** 给人看的区间说明，如「2026-11-06」或「2026-10-31～2026-11-06（近 7 天）」。 */
        val label: String,
        /** 区间内每个自然日的 `yyyy-MM-dd`，升序。 */
        val dayKeys: List<String>
    ) {
        val isSingleDay: Boolean get() = dayKeys.size == 1
    }

    sealed class ResolveResult {
        data class Ok(val window: Window) : ResolveResult()
        data class Err(val message: String) : ResolveResult()
    }

    fun resolve(
        date: String? = null,
        from: String? = null,
        to: String? = null,
        days: Int? = null,
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): ResolveResult {
        val fromT = from?.trim().orEmpty()
        val toT = to?.trim().orEmpty()
        val dateT = date?.trim().orEmpty()

        if (fromT.isNotEmpty() || toT.isNotEmpty()) {
            if (fromT.isEmpty() || toT.isEmpty()) {
                return ResolveResult.Err("from 与 to 需成对提供，格式 yyyy-MM-dd。")
            }
            val start = parseDayStart(fromT, zone)
                ?: return ResolveResult.Err("from 无法解析为日期：$fromT（请用 yyyy-MM-dd）。")
            val endDay = parseDayStart(toT, zone)
                ?: return ResolveResult.Err("to 无法解析为日期：$toT（请用 yyyy-MM-dd）。")
            if (endDay < start) return ResolveResult.Err("to 不能早于 from。")
            val span = daysBetween(start, endDay, zone) + 1
            if (span > 31) return ResolveResult.Err("日期跨度最多 31 天，当前 $span 天。")
            val endExclusive = addDays(endDay, 1, zone)
            val keys = dayKeysInclusive(start, endDay, zone)
            val label = if (keys.size == 1) keys.first() else "${keys.first()}～${keys.last()}（${keys.size} 天）"
            return ResolveResult.Ok(Window(start, endExclusive, label, keys))
        }

        if (dateT.isNotEmpty()) {
            val start = parseDayStart(dateT, zone)
                ?: return ResolveResult.Err("date 无法解析为日期：$dateT（请用 yyyy-MM-dd）。")
            return ResolveResult.Ok(Window(start, addDays(start, 1, zone), dateT, listOf(dateT)))
        }

        if (days != null) {
            if (days !in 1..31) {
                return ResolveResult.Err("days 需在 1–31 之间，当前 $days。")
            }
            val todayStart = startOfDay(now, zone)
            val start = addDays(todayStart, -(days - 1), zone)
            val endExclusive = addDays(todayStart, 1, zone)
            val keys = dayKeysInclusive(start, todayStart, zone)
            val label = if (days == 1) dayKey(todayStart, zone) else "${keys.first()}～${keys.last()}（近 $days 天）"
            return ResolveResult.Ok(Window(start, endExclusive, label, keys))
        }

        val todayStart = startOfDay(now, zone)
        val key = dayKey(todayStart, zone)
        return ResolveResult.Ok(Window(todayStart, addDays(todayStart, 1, zone), key, listOf(key)))
    }

    /** 列出区间内餐食（按日分组），可选附带每日饮水毫升。 */
    fun formatList(
        window: Window,
        meals: List<MealEntity>,
        waterByDayMl: Map<String, Int> = emptyMap()
    ): String {
        val fmtTime = SimpleDateFormat("HH:mm", Locale.CHINA)
        val byDay = meals.groupBy { dayKey(it.eatenAt) }
        val body = buildString {
            var wrote = false
            for (key in window.dayKeys) {
                val dayMeals = byDay[key].orEmpty().sortedBy { it.eatenAt }
                val water = waterByDayMl[key] ?: 0
                if (dayMeals.isEmpty() && water <= 0) continue
                wrote = true
                appendLine("— $key —")
                if (dayMeals.isEmpty()) {
                    appendLine("（无餐食）")
                } else {
                    dayMeals.forEach { m ->
                        val foods = MealItemsCodec.decode(m.itemsJson).foods
                        val names = foods.take(8).joinToString("、") {
                            if (it.category.isNotBlank()) "${it.name}（${it.category}）" else it.name
                        }.ifBlank { "（未写食物）" }
                        appendLine("#${m.id} ${fmtTime.format(Date(m.eatenAt))} ${m.mealType}｜$names")
                    }
                }
                if (water > 0) appendLine("饮水约 ${water} ml")
            }
            if (!wrote) append("这段时间没有餐食或饮水记录。")
        }.trim()
        return buildString {
            appendLine("【餐食列表｜${window.label}】")
            if (meals.isNotEmpty()) appendLine("共 ${meals.size} 餐。")
            append(body)
        }.trim()
    }

    /**
     * 结构摘要：单日给多样性 + 需注意维度；多日给周报式亮点/需注意/建议，并附每天一行。
     */
    fun formatDiet(
        window: Window,
        meals: List<MealEntity>,
        waterByDayMl: Map<String, Int> = emptyMap(),
        groups: Set<SpecialGroup> = emptySet(),
        now: Long = System.currentTimeMillis()
    ): String {
        val todayKey = dayKey(now)
        if (window.isSingleDay) {
            val key = window.dayKeys.first()
            val dayMeals = meals.sortedBy { it.eatenAt }
            val water = waterByDayMl[key] ?: 0
            if (dayMeals.isEmpty() && water <= 0) {
                return "【膳食结构｜${window.label}】当天没有餐食或饮水记录。"
            }
            // 今天可能还没过完：带上当前时刻，未到时间的餐次不算漏餐；历史日期按完整一天。
            val dayNow = now.takeIf { key == todayKey }
            // 复用 digest，但把「今日」换成具体日期，避免模型误以为总是今天。
            val body = MealDigest.digest(dayMeals, water, groups, dayNow)
                .replace("今日已记录", "${key} 已记录")
                .replace("今日暂未记录餐食。", "${key} 暂未记录餐食。")
                .replace("今日饮水", "${key} 饮水")
            val stats = MealDayStats.compute(dayMeals, water, groups, dayNow)
            val warnLines = stats.report.dimensions
                .filter { it.status == DietStatus.WARN }
                .joinToString("\n") { "· ${it.title}：${it.detail}；建议：${it.advice}" }
            return buildString {
                appendLine("【膳食结构｜${window.label}】")
                appendLine(body)
                if (warnLines.isNotEmpty()) {
                    appendLine("需注意明细：")
                    append(warnLines)
                }
            }.trim()
        }

        val grouped = meals.groupBy { dayKey(it.eatenAt) }
        val days = window.dayKeys.map { key ->
            val list = grouped[key].orEmpty().sortedBy { it.eatenAt }
            val foods = list.flatMap { MealItemsCodec.decode(it.itemsJson).foods }
            val water = waterByDayMl[key] ?: 0
            val report = MealDayStats.compute(list, water, groups, now.takeIf { key == todayKey }).report
            MealWeekStats.DayDetail(key, key.substring(5), list.size, foods, list, report)
        }
        val week = MealWeekStats.weekReport(days)
        val recorded = days.count { it.mealCount > 0 || (waterByDayMl[it.dateKey] ?: 0) > 0 }
        return buildString {
            appendLine("【膳食结构｜${window.label}】")
            if (recorded == 0) {
                append("这段时间没有餐食或饮水记录。")
                return@buildString
            }
            appendLine("有记录 $recorded / ${days.size} 天。${week.summary}")
            if (week.highlights.isNotEmpty()) {
                appendLine("亮点：${week.highlights.joinToString("；")}")
            }
            if (week.concerns.isNotEmpty()) {
                appendLine("需注意：${week.concerns.joinToString("；")}")
            }
            if (week.tips.isNotEmpty()) {
                appendLine("建议：${week.tips.joinToString("；")}")
            }
            appendLine("分日：")
            days.forEach { d ->
                val water = waterByDayMl[d.dateKey] ?: 0
                if (d.mealCount == 0 && water <= 0) {
                    appendLine("${d.dateKey}：无记录")
                } else {
                    val cats = MealCategories.orderedPresent(d.foods.map { it.category }.toSet())
                    val warn = d.report.dimensions.filter { it.status == DietStatus.WARN }.map { it.title }
                    append("${d.dateKey}：${d.mealCount} 餐")
                    if (cats.isNotEmpty()) append("，分类 ${cats.joinToString("/")}")
                    append("，种类约 ${d.report.foodKinds}")
                    if (warn.isNotEmpty()) append("，注意 ${warn.joinToString("、")}")
                    if (water > 0) append("，饮水 ${water}ml")
                    appendLine()
                }
            }
        }.trim()
    }

    fun waterMlByDay(entries: List<WaterEntity>, zone: TimeZone = TimeZone.getDefault()): Map<String, Int> =
        entries.groupBy { dayKey(it.at, zone) }.mapValues { (_, list) -> WaterStats.totalMl(list) }

    fun dayKey(ts: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }
        return fmt.format(Date(ts))
    }

    private fun startOfDay(ts: Long, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = ts
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun parseDayStart(s: String, zone: TimeZone): Long? {
        if (!DATE_RE.matches(s)) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = zone
                isLenient = false
            }
            startOfDay(fmt.parse(s)!!.time, zone)
        }.getOrNull()
    }

    private fun addDays(start: Long, delta: Int, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = start
            add(Calendar.DAY_OF_MONTH, delta)
        }.timeInMillis

    private fun daysBetween(start: Long, endDayStart: Long, zone: TimeZone): Int {
        var n = 0
        var cur = start
        while (cur < endDayStart) {
            cur = addDays(cur, 1, zone)
            n++
        }
        return n
    }

    private fun dayKeysInclusive(start: Long, endDayStart: Long, zone: TimeZone): List<String> {
        val out = ArrayList<String>()
        var cur = start
        while (cur <= endDayStart) {
            out += dayKey(cur, zone)
            cur = addDays(cur, 1, zone)
        }
        return out
    }

    private val DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
}
