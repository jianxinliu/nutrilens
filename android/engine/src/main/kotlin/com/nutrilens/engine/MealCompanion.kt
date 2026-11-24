package com.nutrilens.engine

import kotlin.math.roundToInt

/**
 * 含情境、餐后体感与营养估算的餐食记录视图，供陪伴教练与个人规律分析使用。
 */
data class MealCompanionRecord(
    val dateKey: String,
    val mealType: String,
    val eatenAt: Long,
    val foods: List<DietFood>,
    val context: String = "",
    val satiety: String = "",
    val feelings: Set<String> = emptySet(),
    val nutrition: FoodNutrition? = null
)

/** 下一餐行动建议。 */
data class NextMealSuggestion(
    /** 建议归属的餐次，如「午餐」「晚餐」「明日早餐」。 */
    val mealLabel: String,
    /** 一句话核心方向。 */
    val headline: String,
    /** 可直接照抄的搭配例子。 */
    val example: String,
    /** 为什么这样推荐（对应今天缺口或热量/蛋白余量）。 */
    val reason: String
)

/** 个人饮食规律发现（纯本地规则，仅在有真实重复证据时输出，绝不编造）。 */
data class PersonalPattern(
    val id: String,
    val title: String,
    val detail: String,
    val tip: String,
    val tone: PatternTone
)

enum class PatternTone { GOOD, INFO, WARN }

/**
 * 饮食陪伴引擎（纯本地确定性规则）：
 * 1. 基于当天结构缺口 + 热量/蛋白余量 + 当前时段，生成下一餐可直接照抄的补齐方案；
 * 2. 基于近 7–14 天餐食与餐后体感/用餐场景，发现用户个人的真实规律；
 * 3. 计算连续记录天数（Streak），强化正向陪伴。
 */
object MealCompanion {

    /** 解析包装净含量文本（如「50g」「250mL」「净含量 120克」「30g×6」「6×30g」），返回默认单份克数。 */
    fun parseNetContentGrams(netContent: String?): Double? {
        if (netContent.isNullOrBlank()) return null
        val text = netContent.trim()
        // 1) 后置乘数单小包：如「30g×6」「25克*10袋」
        val suffixMulti = Regex("""(\d+(?:\.\d+)?)\s*(?:g|G|克|ml|mL|ML|毫升)\s*[×xX*]\s*(\d+)""").find(text)
        if (suffixMulti != null) {
            val unit = suffixMulti.groupValues[1].toDoubleOrNull()
            if (unit != null && unit.isFinite() && unit in 1.0..1500.0) return unit
        }
        // 2) 前置乘数单小包：如「6×30g」「10袋*25克」
        val prefixMulti = Regex("""(\d+)\s*(?:袋|包|瓶|罐|支|条|盒|个)?\s*[×xX*]\s*(\d+(?:\.\d+)?)\s*(?:g|G|克|ml|mL|ML|毫升)""").find(text)
        if (prefixMulti != null) {
            val unit = prefixMulti.groupValues[2].toDoubleOrNull()
            if (unit != null && unit.isFinite() && unit in 1.0..1500.0) return unit
        }
        // 3) 单一规格：如「50g」「3g」「250mL」「5kg」
        val single = Regex("""(\d+(?:\.\d+)?)\s*(kg|KG|千克|公斤|L|升|g|G|克|ml|mL|ML|毫升)""").find(text)
        if (single != null) {
            val raw = single.groupValues[1].toDoubleOrNull() ?: return null
            if (!raw.isFinite() || raw <= 0.0) return null
            val unit = single.groupValues[2].lowercase()
            val grams = if (unit in setOf("kg", "千克", "公斤", "l", "升")) raw * 1000.0 else raw
            // 小包装放宽至 1g（咖啡粉/海苔等），超过 500g 的大包装默认给 100g 吃一份
            return when {
                grams in 1.0..500.0 -> grams
                grams > 500.0 -> 100.0
                else -> null
            }
        }
        return null
    }

    /** 计算截至今天的连续记录天数（今天未记但昨天记了也算延续中的 streak）。 */
    fun computeStreak(recordedDateKeys: Set<String>, recentDateKeysDesc: List<String>): Int {
        if (recordedDateKeys.isEmpty() || recentDateKeysDesc.isEmpty()) return 0
        var startIdx = 0
        if (recentDateKeysDesc[0] !in recordedDateKeys) {
            if (recentDateKeysDesc.size < 2 || recentDateKeysDesc[1] !in recordedDateKeys) return 0
            startIdx = 1
        }
        var count = 0
        for (i in startIdx until recentDateKeysDesc.size) {
            if (recentDateKeysDesc[i] in recordedDateKeys) count++ else break
        }
        return count
    }

    /**
     * 根据今日已吃情况、目标余量与当前时刻，生成下一餐直接可用的建议。
     * 今日尚无记录时返回 null（先引导记录第一餐）。
     *
     * @param loggedMealTypes 今日已记录的餐次（如 setOf("早餐", "午餐", "晚餐")），用于避免刚吃完晚餐仍推荐晚餐。
     */
    fun suggestNextMeal(
        report: DietDayReport,
        consumed: FoodNutrition?,
        target: DailyNutritionTarget?,
        nowMillis: Long,
        schoolFit: DietSchoolDayReport? = null,
        loggedMealTypes: Set<String> = emptySet()
    ): NextMealSuggestion? {
        if (report.foodKinds <= 0) return null
        val phase = MealClock.phaseOf(nowMillis)
        val hasDinner = MealClock.DINNER in loggedMealTypes
        val hasLunch = MealClock.LUNCH in loggedMealTypes
        val nextLabel = when (phase.key) {
            "breakfast", "morning" -> when {
                hasDinner -> "明日早餐"
                hasLunch -> "晚餐"
                else -> "午餐"
            }
            "lunch", "afternoon" -> if (hasDinner) "明日早餐" else "晚餐"
            "dinner" -> if (!hasDinner && phase.upcomingMainMeals.contains(MealClock.DINNER)) "晚餐" else "明日早餐"
            else -> "明日早餐"
        }

        val warnIds = report.dimensions.filter { it.status == DietStatus.WARN }.map { it.id }.toSet()
        val infoIds = report.dimensions.filter { it.status == DietStatus.INFO }.map { it.id }.toSet()
        val needsVeg = DietQuality.ID_VEG_FRUIT in warnIds || DietQuality.ID_VEG_FRUIT in infoIds
        val needsProtein = DietQuality.ID_PROTEIN in warnIds ||
            (target != null && consumed != null && consumed.protein < target.proteinGrams * 0.55)
        val needsWholeGrain = DietQuality.ID_WHOLE_GRAIN in warnIds || DietQuality.ID_WHOLE_GRAIN in infoIds
        val needsDairyBean = DietQuality.ID_DAIRY_SOY_NUTS in warnIds
        val heavyOilSalt = DietQuality.ID_OIL_SALT in warnIds
        val kcalRemaining = if (target != null && consumed != null && consumed.kcal > 0) {
            (target.kcal - consumed.kcal).roundToInt()
        } else null
        val tightBudget = kcalRemaining != null && kcalRemaining < 450 && nextLabel != "明日早餐"

        val parts = ArrayList<String>()
        val reasons = ArrayList<String>()
        if (needsVeg) {
            parts += "1 份深色绿叶菜（西兰花/菠菜/油麦菜）"
            reasons += "今日蔬果偏少"
        }
        if (needsProtein) {
            parts += if (heavyOilSalt || tightBudget) "清蒸鱼/水煮虾/鸡胸或嫩豆腐" else "鱼虾/蛋/瘦肉或豆腐"
            if (target != null && consumed != null && consumed.protein < target.proteinGrams * 0.55) {
                val gap = (target.proteinGrams - consumed.protein).roundToInt().coerceAtLeast(10)
                reasons += "蛋白还差约 ${gap}g"
            } else {
                reasons += "优质蛋白来源待补齐"
            }
        }
        if (needsWholeGrain && parts.size < 3) {
            parts += if (tightBudget) "小半碗杂粮饭或半根玉米" else "杂粮饭/燕麦或蒸红薯"
            reasons += "全谷杂粮还没吃到"
        }
        if (needsDairyBean && parts.size < 2) {
            parts += "一杯无糖酸奶/纯奶或豆浆"
            reasons += "奶豆坚果暂缺"
        }

        // 若流派有明确缺口且常规维度基本齐了，优先采纳流派提示
        val schoolWarn = schoolFit?.gaps?.firstOrNull { it.status == DietStatus.WARN }
        if (parts.isEmpty() && schoolWarn != null) {
            return NextMealSuggestion(
                mealLabel = nextLabel,
                headline = "${nextLabel}贴合「${schoolFit.schoolTitle}」补齐一项",
                example = schoolWarn.advice,
                reason = schoolWarn.detail
            )
        }

        if (parts.isEmpty()) {
            val budgetNote = when {
                tightBudget -> "今日热量余量约 ${kcalRemaining} kcal，${nextLabel}清淡七分饱即可。"
                kcalRemaining != null && nextLabel != "明日早餐" -> "今日热量余量约 ${kcalRemaining} kcal，继续按「半盘菜 + 掌心蛋白 + 拳头主食」搭配。"
                else -> "今天结构已经很均衡，${nextLabel}保持清淡多样就好。"
            }
            return NextMealSuggestion(
                mealLabel = nextLabel,
                headline = "${nextLabel}保持均衡节奏",
                example = if (nextLabel == "明日早餐") "全麦面包/燕麦 + 1 个鸡蛋 + 一杯纯奶或无糖豆浆" else "清炒时蔬 + 掌心大小鱼/瘦肉 + 半碗杂粮饭",
                reason = budgetNote
            )
        }

        val headline = when {
            heavyOilSalt -> "${nextLabel}改清淡蒸煮，把蔬果补回来"
            tightBudget -> "${nextLabel}高蛋白高纤维、控油控主食"
            needsVeg && needsProtein -> "${nextLabel}优先补绿叶菜和优质蛋白"
            needsVeg -> "${nextLabel}重点补一份深色蔬菜"
            needsProtein -> "${nextLabel}把优质蛋白拉起来"
            else -> "${nextLabel}补齐「${reasons.first()}」"
        }

        val budgetSuffix = if (kcalRemaining != null && nextLabel != "明日早餐") {
            if (kcalRemaining > 0) "；今日余量约 ${kcalRemaining} kcal" else "；今日热量已接近上限，建议清淡少油"
        } else ""

        return NextMealSuggestion(
            mealLabel = nextLabel,
            headline = headline,
            example = parts.joinToString(" + "),
            reason = reasons.distinct().joinToString("、") + budgetSuffix
        )
    }

    /**
     * 分析近 7–14 天的餐食与体感/场景，找出真正重复出现的个人规律（至少 2 次才触发）。
     *
     * @param todayDateKey 当前日期键（yyyy-MM-dd）；与 [nowMillis] 一起用于在今天未过完时，
     *   避免把尚未吃完的当天拉进多日均值，导致虚假「热量/蛋白偏低」提醒。
     */
    fun analyzePatterns(
        records: List<MealCompanionRecord>,
        target: DailyNutritionTarget? = null,
        todayDateKey: String? = null,
        nowMillis: Long = 0L
    ): List<PersonalPattern> {
        if (records.size < 2) return emptyList()
        val result = ArrayList<PersonalPattern>()

        // 1. 餐后「犯困」与精制主食/偏饱关联
        val sleepyMeals = records.filter { "犯困" in it.feelings }
        if (sleepyMeals.size >= 2) {
            val refinedSleepy = sleepyMeals.count { m ->
                m.foods.any { f ->
                    val tags = FoodTagger.tags(f.name, f.category) + f.tagHints
                    FoodTag.REFINED_GRAIN in tags && FoodTag.WHOLE_GRAIN !in tags
                }
            }
            val peakMeal = uniqueMostCommonMealType(sleepyMeals)
            val detail = when {
                refinedSleepy >= 2 ->
                    "近期记录了 ${sleepyMeals.size} 次餐后犯困，其中 $refinedSleepy 次搭配了较多精制米面。"
                peakMeal != null ->
                    "近期有 ${sleepyMeals.size} 次餐后出现犯困，多集中在${peakMeal}后。"
                else ->
                    "近期有 ${sleepyMeals.size} 次餐后出现犯困，分布在多个餐次。"
            }
            result += PersonalPattern(
                id = "sleepy_pattern",
                title = "餐后犯困线索",
                detail = detail,
                tip = "试试把一半主食换成杂粮/玉米，或调整进餐顺序：先吃蔬菜和蛋白质，最后吃主食。",
                tone = PatternTone.WARN
            )
        }

        // 2. 餐后「胀气 / 胃不适」线索（食材按餐去重，防止同一餐重复录入误判为多次）
        val gutMeals = records.filter { "胀气" in it.feelings || "胃不适" in it.feelings }
        if (gutMeals.size >= 2) {
            val commonFoods = gutMeals
                .flatMap { m -> m.foods.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct() }
                .groupingBy { it }.eachCount()
                .filter { it.value >= 2 }
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(2).map { it.key }
            val detail = if (commonFoods.isNotEmpty()) {
                "有 ${gutMeals.size} 次出现胀气或胃部不适，期间重复出现：${commonFoods.joinToString("、")}。"
            } else {
                "近期有 ${gutMeals.size} 次记录胀气或胃不适，建议放慢进食速度、留意产气或重油食材。"
            }
            result += PersonalPattern(
                id = "gut_pattern",
                title = "肠胃体感提示",
                detail = detail,
                tip = "下次吃相似搭配时可以减量观察，或向顾问咨询适合自己的温和替代食材。",
                tone = PatternTone.WARN
            )
        }

        // 3. 外卖占比与油盐倾向
        val takeaway = records.filter { it.context == "外卖" }
        val contextTagged = records.count { it.context.isNotBlank() }
        if (takeaway.size >= 3 && contextTagged >= 3) {
            val oilyCount = takeaway.count { m ->
                m.foods.any { f ->
                    val tags = FoodTagger.tags(f.name, f.category) + f.tagHints
                    FoodTag.FRIED in tags || FoodTag.PICKLED_SALTED in tags || FoodTag.PROCESSED_MEAT in tags
                } || (m.nutrition != null && m.nutrition.sodium > 1000.0)
            }
            val detail = if (oilyCount >= 2) {
                "近期点了 ${takeaway.size} 次外卖，其中 $oilyCount 次偏油或偏咸。"
            } else {
                "近期有 ${takeaway.size} 餐来自外卖（占已标注餐次的 ${(takeaway.size * 100 / contextTagged)}%）。"
            }
            result += PersonalPattern(
                id = "takeaway_pattern",
                title = "外卖频率观察",
                detail = detail,
                tip = "点外卖时优先选清蒸/白灼/汤面少喝汤，随手多点一份青菜能稳住整天结构。",
                tone = if (oilyCount >= 2) PatternTone.WARN else PatternTone.INFO
            )
        }

        // 4. 饱腹感偏撑（最高餐次平票时不硬点名单一餐次）
        val overfull = records.filter { it.satiety == "撑了" || it.satiety == "偏饱" }
        if (overfull.size >= 2) {
            val peakType = uniqueMostCommonMealType(overfull)
            val title = if (peakType != null) "${peakType}容易吃撑" else "近期容易吃撑"
            val detail = if (peakType != null) {
                "近期有 ${overfull.size} 次记录「偏饱/撑了」，集中在${peakType}。"
            } else {
                "近期有 ${overfull.size} 次记录「偏饱/撑了」，分布在多个餐次。"
            }
            val tipPrefix = peakType?.let { "${it}前" } ?: "餐前"
            result += PersonalPattern(
                id = "satiety_pattern",
                title = title,
                detail = detail,
                tip = "${tipPrefix}先喝小半杯温水、放慢前 10 分钟节奏，到七八分饱停筷会更轻松。",
                tone = PatternTone.INFO
            )
        }

        // 5. 正向规律：精力好 / 很满足
        val goodMeals = records.filter { "精力好" in it.feelings || "很满足" in it.feelings }
        if (goodMeals.size >= 2) {
            val hasProteinAndVeg = goodMeals.count { m ->
                val tags = m.foods.flatMap { FoodTagger.tags(it.name, it.category) + it.tagHints }.toSet()
                (FoodTag.VEG in tags || FoodTag.DARK_VEG in tags) &&
                    (FoodTag.EGG in tags || FoodTag.FISH in tags || FoodTag.POULTRY in tags || FoodTag.RED_MEAT in tags || FoodTag.SOY in tags)
            }
            val detail = if (hasProteinAndVeg >= 2) {
                "有 ${goodMeals.size} 次餐后感觉精力好/很满足，大多同时包含蔬菜和优质蛋白。"
            } else {
                "近期有 ${goodMeals.size} 餐吃后体感很舒服，已经慢慢找到适合自己的搭配。"
            }
            result += PersonalPattern(
                id = "positive_feeling",
                title = "你的高能量搭配",
                detail = detail,
                tip = "可以把这类体感好的搭配记作「常吃」，忙碌时直接复用。",
                tone = PatternTone.GOOD
            )
        }

        // 6. 多日热量与蛋白质趋势（排除尚未过完的今天，至少 3 个完整日才触发）
        val excludeToday = todayDateKey != null &&
            nowMillis > 0L &&
            MealClock.phaseOf(nowMillis).upcomingMainMeals.isNotEmpty()
        val byDate = records
            .filterNot { excludeToday && it.dateKey == todayDateKey }
            .groupBy { it.dateKey }
            .mapValues { (_, list) ->
                val withNut = list.mapNotNull { it.nutrition }.filter { it.kcal > 0.0 }
                if (withNut.isEmpty()) null else withNut.fold(FoodNutrition.ZERO) { a, b -> a + b }
            }
            .values.filterNotNull()
        if (byDate.size >= 3) {
            val avgKcal = byDate.map { it.kcal }.average().roundToInt()
            val avgProtein = byDate.map { it.protein }.average().roundToInt()
            if (target != null) {
                val targetP = target.proteinGrams.roundToInt()
                val targetK = target.kcal.roundToInt()
                val pGap = targetP - avgProtein
                val tone = when {
                    pGap >= 15 -> PatternTone.WARN
                    avgKcal > targetK + 300 -> PatternTone.WARN
                    else -> PatternTone.GOOD
                }
                val detail = "近 ${byDate.size} 个完整日日均约 $avgKcal kcal（参考 $targetK kcal），蛋白质日均 ${avgProtein}g（参考 ${targetP}g）。"
                val tip = when {
                    pGap >= 15 -> "蛋白质平均偏低约 ${pGap}g，每天多加 1 个鸡蛋 + 1 杯奶/豆浆就能轻松补上。"
                    avgKcal > targetK + 300 -> "日均热量略高于目标，先从减少含糖饮料、油炸和晚间加餐入手最轻松。"
                    else -> "热量与蛋白质整体贴合你的目标节奏，保持这个稳定度即可。"
                }
                result += PersonalPattern(
                    id = "macro_trend",
                    title = "近 ${byDate.size} 天能量与蛋白节奏",
                    detail = detail,
                    tip = tip,
                    tone = tone
                )
            }
        }

        return result.take(4)
    }

    /** 仅当存在唯一最高频餐次时返回该餐次名；平票时返回 null 避免随意点名。 */
    private fun uniqueMostCommonMealType(records: List<MealCompanionRecord>): String? {
        val counts = records.groupingBy { it.mealType }.eachCount()
        val maxVal = counts.values.maxOrNull() ?: return null
        val winners = counts.filterValues { it == maxVal }.keys
        return if (winners.size == 1) winners.first() else null
    }
}
