package com.nutrilens.engine

/**
 * 一周里某一天的结构快照，供周报聚合使用。
 * [dateKey] 用 yyyy-MM-dd，便于跨层对账；[report] 是当天 [DietQuality.analyzeDay] 的结果。
 */
data class DietWeekDay(
    val dateKey: String,
    val report: DietDayReport
)

/** 单个维度在一周内的出现频次。 */
data class DietWeekDimensionStat(
    val id: String,
    val title: String,
    val warnDays: Int,
    val goodDays: Int,
    val infoDays: Int
) {
    val recordedDays: Int get() = warnDays + goodDays + infoDays
}

/**
 * 近 7 天膳食结构周报。纯本地、不含热量/克数。
 *
 * [highlights] 是做得好的地方，[concerns] 是反复出现的缺口，[tips] 是下周可执行的补法，
 * 都由规则生成，保证口径稳定可复现。
 */
data class DietWeekReport(
    val recordedDays: Int,
    val totalFoodKinds: Int,
    val dimensionStats: List<DietWeekDimensionStat>,
    val highlights: List<String>,
    val concerns: List<String>,
    val tips: List<String>,
    val summary: String,
    /** 有记录但记录不全（见 [DietDayReport.recordIncomplete]）、没有计入维度统计的天数。 */
    val incompleteDays: Int = 0
) {
    val hasContent: Boolean get() = recordedDays > 0
}

/**
 * 周报聚合：输入近 7 天每天的结构评估，输出「亮点 / 需注意 / 下周补法」。
 * 只统计有记录的天；无记录时返回空周报，不编造结论。
 * 记录不全的过去日只计入「记了几天、吃了几种」，不计入各维度的良好/需补天数。
 */
object DietWeek {

    /** 指南建议每周食物种类 ≥25。 */
    const val WEEKLY_KIND_TARGET = 25

    /** 某维 WARN 天数达到此阈值才进入「需注意」。 */
    const val WARN_DAY_THRESHOLD = 3

    fun analyze(days: List<DietWeekDay>): DietWeekReport {
        val recorded = days.filter { it.report.foodKinds > 0 }
        if (recorded.isEmpty()) {
            return DietWeekReport(
                recordedDays = 0,
                totalFoodKinds = 0,
                dimensionStats = emptyList(),
                highlights = emptyList(),
                concerns = emptyList(),
                tips = emptyList(),
                summary = "近 7 天还没有餐食记录，先从拍下第一餐开始吧。"
            )
        }

        // 默认用每天种类数求和作为「粗种类」；真正跨天去重由 analyze(days, uniqueFoodNames) 覆盖。
        val roughKinds = recorded.sumOf { it.report.foodKinds }
        val assessed = recorded.filterNot { it.report.recordIncomplete }
        val incompleteDays = recorded.size - assessed.size

        val titleById = LinkedHashMap<String, String>()
        assessed.forEach { day ->
            day.report.dimensions.forEach { d -> titleById.putIfAbsent(d.id, d.title) }
        }
        val stats = titleById.map { (id, title) ->
            var warn = 0; var good = 0; var info = 0
            assessed.forEach { day ->
                when (day.report.dimensions.firstOrNull { it.id == id }?.status) {
                    DietStatus.WARN -> warn++
                    DietStatus.GOOD -> good++
                    DietStatus.INFO -> info++
                    null -> Unit
                }
            }
            DietWeekDimensionStat(id, title, warn, good, info)
        }

        val highlights = ArrayList<String>()
        val concerns = ArrayList<String>()
        stats.forEach { s ->
            if (s.goodDays >= WARN_DAY_THRESHOLD && s.warnDays == 0) {
                highlights += "${s.title}有 ${s.goodDays} 天表现良好"
            }
            if (s.warnDays >= WARN_DAY_THRESHOLD) {
                concerns += "${s.title}有 ${s.warnDays} 天需要注意"
            }
        }
        if (recorded.size >= 5) {
            highlights.add(0, "这周坚持记录了 ${recorded.size} 天")
        }

        val tips = tipsFor(stats).take(3)
        val summary = buildSummary(recorded.size, roughKinds, concerns, highlights, incompleteDays)

        return DietWeekReport(
            recordedDays = recorded.size,
            totalFoodKinds = roughKinds,
            dimensionStats = stats,
            highlights = highlights.take(3),
            concerns = concerns.take(4),
            tips = tips,
            summary = summary,
            incompleteDays = incompleteDays
        )
    }

    /**
     * 带跨天去重种类数的周报。
     * [uniqueFoodNames] 是近 7 天所有已记录食物名的去重集合；为空时回退到 [analyze] 的粗种类。
     */
    fun analyze(
        days: List<DietWeekDay>,
        uniqueFoodNames: Set<String>
    ): DietWeekReport {
        val base = analyze(days)
        if (!base.hasContent) return base
        val kinds = uniqueFoodNames.map { it.trim() }.filter { it.isNotEmpty() }.toSet().size
        val kindsToUse = if (kinds > 0) kinds else base.totalFoodKinds
        val summary = buildSummary(base.recordedDays, kindsToUse, base.concerns, base.highlights, base.incompleteDays)
        val highlights = base.highlights.toMutableList()
        if (kindsToUse >= WEEKLY_KIND_TARGET && highlights.none { it.contains("种类") }) {
            highlights.add(0, "一周吃了约 $kindsToUse 种食物，达到指南建议")
        } else if (kindsToUse > 0 && kindsToUse < WEEKLY_KIND_TARGET && highlights.none { it.contains("种类") }) {
            // 种类不足不算 highlight，留给 concerns/tips
        }
        val concerns = base.concerns.toMutableList()
        if (kindsToUse in 1 until WEEKLY_KIND_TARGET && concerns.none { it.contains("种类") }) {
            concerns.add(0, "一周约 $kindsToUse 种食物，指南建议每周 ≥$WEEKLY_KIND_TARGET 种")
        }
        return base.copy(
            totalFoodKinds = kindsToUse,
            highlights = highlights.take(3),
            concerns = concerns.take(4),
            summary = summary,
            tips = mergeKindTip(base.tips, kindsToUse)
        )
    }

    private fun mergeKindTip(tips: List<String>, kinds: Int): List<String> {
        if (kinds >= WEEKLY_KIND_TARGET) return tips
        // 周报界面在每条补法前加「下周试试：」，补法本身不写「下周」，免得重复。
        val tip = "多换几种食物，朝每周 $WEEKLY_KIND_TARGET 种靠近"
        return (listOf(tip) + tips).distinct().take(3)
    }

    private fun tipsFor(stats: List<DietWeekDimensionStat>): List<String> {
        val map = mapOf(
            DietQuality.ID_DIVERSITY to "每天多加 1–2 样不同食物，凑够 12 种",
            DietQuality.ID_VEG_FRUIT to "保证每天有一份深色蔬菜或一份水果",
            DietQuality.ID_DAIRY_SOY_NUTS to "每天留一杯奶、一份豆制品或一小把坚果",
            DietQuality.ID_WHOLE_GRAIN to "主食里固定换一份全谷杂粮或薯类",
            DietQuality.ID_PROTEIN to "蛋白换着吃鱼、禽、蛋、豆，少选加工肉",
            DietQuality.ID_OIL_SALT to "少油炸、少腌制，清淡几餐",
            DietQuality.ID_SUGAR to "含糖饮料换成白水或无糖茶",
            DietQuality.ID_GLYCEMIC to "主食掺点糙米、燕麦或杂豆，少油炸甜饮",
            DietQuality.ID_REGULARITY to "三餐尽量按点，别连续漏餐",
            DietQuality.ID_WATER to "记得补水，一天大约 1500 ml"
        )
        return stats.filter { it.warnDays >= WARN_DAY_THRESHOLD }
            .mapNotNull { map[it.id] }
    }

    private fun buildSummary(
        recordedDays: Int,
        kinds: Int,
        concerns: List<String>,
        highlights: List<String>,
        incompleteDays: Int
    ): String {
        val head = "近 7 天记了 $recordedDays 天，约 $kinds 种食物。"
        val note = if (incompleteDays > 0) "其中 $incompleteDays 天记录不全，未计入结构统计。" else ""
        if (incompleteDays >= recordedDays) return head + note
        val focus = concerns.firstOrNull() ?: highlights.firstOrNull()
        return head + note + if (focus != null) "$focus。" else "结构大体平稳，继续保持。"
    }
}
