package com.nutrilens.engine

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 估算来源分层：
 * - [PACKAGED_EXACT]：包装营养成分表（每 100g 精确值 × 克数），置信度最高；
 * - [LOCAL_TABLE_CALIBRATED]：模型识别出克数与烹饪系数，经本地食物成分表交叉校准；
 * - [AI_ESTIMATED]：本地库未命中，使用 AI 视觉/文字估算值（已通过能量-宏量自洽校验）；
 * - [LOCAL_DEFAULT]：模型未返回克数/营养，按本地食物表常见一份估算。
 */
enum class NutritionSource {
    PACKAGED_EXACT,
    LOCAL_TABLE_CALIBRATED,
    AI_ESTIMATED,
    LOCAL_DEFAULT
}

/** 营养估算区间与来源，用于「单值 + 诚实范围」展示。 */
data class NutritionEstimate(
    val grams: Double,
    val nutrition: FoodNutrition,
    val kcalMin: Double,
    val kcalMax: Double,
    val source: NutritionSource,
    val note: String = ""
) {
    /** 置信度简短标签。 */
    val confidenceLabel: String
        get() = when (source) {
            NutritionSource.PACKAGED_EXACT -> "包装精确"
            NutritionSource.LOCAL_TABLE_CALIBRATED -> "表校准"
            NutritionSource.AI_ESTIMATED -> "AI 估算"
            NutritionSource.LOCAL_DEFAULT -> "常份参考"
        }
}

/** 烹饪吸油/调料对热量与脂肪、钠的温和修正系数。 */
enum class CookingMethod(
    val key: String,
    val label: String,
    val extraFatPer100g: Double,
    val extraSodiumPer100g: Double
) {
    RAW_STEAMED("steamed", "生吃/蒸煮", 0.0, 0.0),
    STIR_FRY("stir_fry", "常规炒菜", 3.5, 220.0),
    BRAISED("braised", "红烧/重油酱烧", 6.5, 420.0),
    DEEP_FRIED("fried", "油炸/裹粉炸", 11.0, 260.0);

    companion object {
        fun fromKey(raw: String?): CookingMethod? = when (raw?.trim()?.lowercase()) {
            "raw", "steamed", "boiled", "生吃", "蒸", "煮", "白灼" -> RAW_STEAMED
            "stir_fry", "sauteed", "炒", "清炒", "小炒" -> STIR_FRY
            "braised", "stewed", "红烧", "干锅", "水煮", "酱烧" -> BRAISED
            "fried", "deep_fried", "油炸", "炸", "酥炸" -> DEEP_FRIED
            else -> null
        }

        /** 根据食物名与标签兜底判断烹饪方式。 */
        fun infer(name: String, tags: Set<String>): CookingMethod {
            if ("fried" in tags || listOf("炸", "酥", "油条", "薯条", "天妇罗").any { name.contains(it) }) {
                return DEEP_FRIED
            }
            if (listOf("红烧", "干锅", "水煮肉", "水煮鱼", "回锅", "糖醋", "宫保", "鱼香", "地三鲜", "锅包肉", "卤").any { name.contains(it) }) {
                return BRAISED
            }
            if (listOf("炒", "爆", "溜", "煎", "焖").any { name.contains(it) }) {
                return STIR_FRY
            }
            return RAW_STEAMED
        }
    }
}

/**
 * 四层高精度餐食营养估算器（纯 Kotlin，可单测）。
 *
 * 解决单一纯 LLM 估算漂移问题：
 * 1. 若有精确每 100g 包装数据（[exactPer100g]），直接按克数精确计算（±5% 区间）。
 * 2. 若本地食物表精准命中（含单字保护、形态后缀保护、分类兼容性校验），以本地每 100g 值为锚点，
 *    仅对非成品原料叠加烹饪吸油/调料修正，再与模型估算交叉核验。
 * 3. 未命中本地库但模型给了宏量，用 4/9/4 热量自洽公式校验；零卡饮品不落入高热量默认兜底。
 * 4. 都缺省时，按分类给出保守的每 100g 兜底并标注较大区间，诚实呈现不确定性。
 */
object MealNutritionEstimator {

    private val COOKING_PREFIXES = listOf(
        "蒜蓉清炒", "蒜蓉", "清炒", "白灼", "水煮", "清蒸", "凉拌", "手撕", "干煸", "爆炒", "小炒",
        "红烧", "香煎", "油煎", "生煎", "干煎", "炭烤", "烤", "蒸", "煮", "炒", "炖", "焖", "拌", "卤",
        "冰", "热", "温", "无糖", "低脂", "脱脂", "全脂", "鲜", "生", "熟"
    )

    private val PREPARED_CATEGORIES = setOf("菜品", "快餐", "汤羹", "零食", "饮品", "早餐")

    private val PREPARED_NAME_MARKERS = listOf(
        "炒饭", "炒面", "炒粉", "炒米粉", "油条", "薯条", "薯片", "炸鸡", "方便面", "汉堡", "披萨",
        "红烧", "宫保", "鱼香", "麻婆", "水饺", "包子", "馄饨", "肠粉", "葱油饼", "手抓饼", "煎饼",
        "生煎", "锅贴", "烧麦", "韭菜盒", "春卷", "南瓜饼", "煲仔饭", "拉面", "刀削面", "热干面",
        "炸酱面", "阳春面", "意大利面", "小笼包", "凉拌", "清炒", "蒜蓉", "干煸", "干锅", "水煮",
        "回锅", "糖醋", "辣子", "口水鸡", "白切鸡", "啤酒鸭", "油焖", "酸菜鱼", "麻辣", "冒菜", "烤串",
        "肉夹馍", "黄焖鸡", "螺蛳粉", "酸辣粉", "煎蛋", "茶叶蛋", "三明治", "饭团", "烧饼", "饼干",
        "蛋糕", "月饼", "粽子", "面包", "吐司", "花卷", "火腿", "香肠", "培根", "午餐肉", "鱼丸",
        "鱼豆腐", "豆腐干", "香干", "素鸡", "油豆腐", "豆腐泡", "腐乳", "豆豉", "咸鸭蛋", "皮蛋"
    )

    /** 加工形态或跨品类衍生词：查询含这些词时，不能回退到不含它的基础原料（如「凤梨酥→梨」「黄豆芽→黄豆」）。 */
    private val FORM_SUFFIX_MARKERS = listOf(
        "酥", "蛋糕", "饼干", "派", "条", "片", "脆", "糖果", "糖", "冰淇淋", "雪糕", "奶茶",
        "果汁", "饮料", "油", "酱", "汁", "芽", "苗", "叶", "皮", "壳", "糕", "干", "脯",
        "饺", "包", "卷", "饼", "面", "粉", "粥", "汤", "羹", "酒", "醋", "茶"
    )

    private val ZERO_CAL_DRINK_MARKERS = listOf(
        "白开水", "矿泉水", "纯净水", "苏打水", "气泡水", "美式", "黑咖啡", "黑咖", "意式浓缩",
        "无糖茶", "纯茶", "绿茶", "红茶", "乌龙茶", "普洱茶", "白茶", "花茶", "茉莉花茶", "菊花茶",
        "大麦茶", "荞麦茶", "决明子茶", "东方树叶", "无糖可乐", "零度可乐", "零卡", "0卡", "无糖汽水"
    )

    private val NON_ZERO_DRINK_EXCLUSIONS = listOf(
        "拿铁", "摩卡", "玛奇朵", "卡布奇诺", "奶盖", "奶茶", "芝士", "糖", "蜂蜜", "果茶", "果汁",
        "燕麦奶", "生椰", "椰乳", "炼乳", "奶油", "饼干", "蛋糕", "冰淇淋", "雪糕", "酥", "月饼", "巧克力"
    )

    /**
     * 估算单条食物的营养与诚实区间。
     *
     * @param name 食物名称
     * @param category 粗分类（主食/蛋白质/蔬菜/水果/奶类/零食甜点/其他）
     * @param grams 用户或 AI 估算克数（≤0 时按本地默认份量或分类默认份量）
     * @param tags 属性标签（如 fried / pickled_salted）
     * @param cookingKey 模型识别出的烹饪方式 key，可空
     * @param aiTotal 若模型直接返回了该份的估算营养（非每 100g），传此项参与交叉校验
     * @param exactPer100g 若来自包装营养成分表扫描，传精确每 100g 数据
     */
    fun estimateItem(
        name: String,
        category: String,
        grams: Double? = null,
        tags: Set<String> = emptySet(),
        cookingKey: String? = null,
        aiTotal: FoodNutrition? = null,
        exactPer100g: FoodNutrition? = null
    ): NutritionEstimate {
        // 1) 包装精确数据优先
        if (exactPer100g != null) {
            val g = sanitizeGrams(grams, defaultGrams = 100.0, min = 1.0)
            val factor = g / 100.0
            val n = roundNutrition(scale(exactPer100g, factor))
            return NutritionEstimate(
                grams = round1(g),
                nutrition = n,
                kcalMin = round0(n.kcal * 0.95),
                kcalMax = round0(n.kcal * 1.05),
                source = NutritionSource.PACKAGED_EXACT,
                note = "按包装营养表 ${round0(g).toInt()}g 计算"
            )
        }

        // 1.5) 零卡/极低卡纯饮品保护（黑咖啡、无糖茶、苏打水等绝不落入高热量兜底）
        if (isZeroCalDrink(name, category)) {
            val g = sanitizeGrams(grams, defaultGrams = 300.0, min = 1.0)
            val validZeroAi = aiTotal?.takeIf { isPlausible(it, allowZero = true) && it.kcal <= 15.0 }
            val n = roundNutrition(validZeroAi ?: FoodNutrition(kcal = 0.0, protein = 0.0, fat = 0.0, carbs = 0.0, fiber = 0.0, sodium = 5.0))
            return NutritionEstimate(
                grams = round1(g),
                nutrition = n,
                kcalMin = 0.0,
                kcalMax = round0((n.kcal + 5.0).coerceAtMost(15.0)),
                source = NutritionSource.LOCAL_TABLE_CALIBRATED,
                note = "无糖/低卡饮品约 ${round0(g).toInt()}ml"
            )
        }

        val matched = matchLocalFood(name, category)
        val cooking = CookingMethod.fromKey(cookingKey) ?: CookingMethod.infer(name, tags)

        // 2) 本地食物表精准命中 → 以本地每 100g 为基准 + 非成品才加烹饪修正，再与 AI 估算交叉校准
        if (matched != null) {
            val g = sanitizeGrams(grams, defaultGrams = matched.baseGrams, min = 1.0)
            val prepared = isAlreadyPreparedDish(matched)
            val tableBase = if (prepared) {
                scale(matched.per100g, g / 100.0)
            } else {
                applyCooking(scale(matched.per100g, g / 100.0), g, matched.name, cooking)
            }
            val validAi = aiTotal?.takeIf { isPlausible(it, allowZero = matched.per100g.kcal <= 5.0) }
            val finalNutrition = if (validAi != null) {
                reconcile(tableBase, enforceMacroConsistency(validAi))
            } else {
                tableBase
            }
            val spread = if (grams != null && grams.isFinite() && grams > 0.0) 0.12 else 0.18
            val rounded = roundNutrition(finalNutrition)
            val note = buildString {
                append("对照「${matched.name}」约 ${round0(g).toInt()}g")
                if (cooking != CookingMethod.RAW_STEAMED && !prepared) {
                    append(" · 含${cooking.label}修正")
                }
            }
            return NutritionEstimate(
                grams = round1(g),
                nutrition = rounded,
                kcalMin = round0(rounded.kcal * (1.0 - spread)),
                kcalMax = round0(rounded.kcal * (1.0 + spread)),
                source = if ((grams != null && grams.isFinite() && grams > 0.0) || validAi != null) {
                    NutritionSource.LOCAL_TABLE_CALIBRATED
                } else {
                    NutritionSource.LOCAL_DEFAULT
                },
                note = note
            )
        }

        // 3) 库外食物但模型给了宏量 → 做 4/9/4 热量自洽校正
        val validAi = aiTotal?.takeIf { isPlausible(it, allowZero = false) }
        if (validAi != null) {
            val g = sanitizeGrams(grams, defaultGrams = defaultGramsForCategory(category), min = 1.0)
            val consistent = roundNutrition(enforceMacroConsistency(validAi))
            return NutritionEstimate(
                grams = round1(g),
                nutrition = consistent,
                kcalMin = round0(consistent.kcal * 0.82),
                kcalMax = round0(consistent.kcal * 1.18),
                source = NutritionSource.AI_ESTIMATED,
                note = "AI 视觉/文字估算约 ${round0(g).toInt()}g（已做宏量自洽校验）"
            )
        }

        // 4) 分类保守兜底（无库匹配、无 AI 估算时，保证手动添加也有合理参考）
        val g = sanitizeGrams(grams, defaultGrams = defaultGramsForCategory(category), min = 1.0)
        val per100 = fallbackPer100g(category)
        val n = roundNutrition(applyCooking(scale(per100, g / 100.0), g, name, cooking))
        return NutritionEstimate(
            grams = round1(g),
            nutrition = n,
            kcalMin = round0(n.kcal * 0.78),
            kcalMax = round0(n.kcal * 1.22),
            source = NutritionSource.LOCAL_DEFAULT,
            note = "按「$category」常份 ${round0(g).toInt()}g 估算"
        )
    }

    /**
     * 严格本地食物匹配：避免单字误配（凤梨酥→梨、虾条→虾）、形态词误配（黄豆芽→黄豆、玉米油→玉米）
     * 及跨品类误配（酸奶蛋糕→酸奶）。支持剥离常见烹饪前缀后精确匹配原料（白灼虾→虾、清蒸西兰花→西兰花）。
     */
    internal fun matchLocalFood(name: String, category: String): MealFood? {
        val rawNorm = normalizeName(name)
        if (rawNorm.isEmpty()) return null

        // 先尝试原名与剥离烹饪前缀后的核心名精确命中
        val stripped = stripCookingPrefix(rawNorm)
        val directCandidates = MealLog.matchFoods(name, limit = 12)
        directCandidates.firstOrNull { it.score == 100 && isCategoryCompatible(it.food, category, exact = true) }
            ?.let { return it.food }

        if (stripped.isNotEmpty() && stripped != rawNorm) {
            val strippedMatches = MealLog.matchFoods(stripped, limit = 8)
            strippedMatches.firstOrNull { it.score == 100 && isCategoryCompatible(it.food, category, exact = true) }
                ?.let { return it.food }
        }

        // 模糊命中必须通过：非单字、形态词不冲突、分类兼容、覆盖率 ≥ 0.5
        val queryToCompare = stripped.ifEmpty { rawNorm }
        val pool = if (stripped.isNotEmpty() && stripped != rawNorm) {
            (directCandidates + MealLog.matchFoods(stripped, limit = 8)).distinctBy { it.food.id }
        } else {
            directCandidates
        }

        return pool.firstOrNull { match ->
            val cand = match.matchedText
            if (cand.length <= 1) return@firstOrNull false
            if (!isCategoryCompatible(match.food, category, exact = false)) return@firstOrNull false
            if (hasFormConflict(rawNorm, match.food.name)) return@firstOrNull false
            val maxLen = maxOf(queryToCompare.length, cand.length).coerceAtLeast(1)
            val minLen = minOf(queryToCompare.length, cand.length)
            val coverage = minLen.toDouble() / maxLen.toDouble()
            // 仅当包含关系成立且长度覆盖率足够时才接受
            (queryToCompare.contains(cand) || cand.contains(queryToCompare)) && coverage >= 0.5
        }?.food
    }

    /** 当用户把某一项从旧克数调整为新克数时，等比例缩放已有营养值。 */
    fun scaleNutrition(old: FoodNutrition, oldGrams: Double, newGrams: Double): FoodNutrition {
        if (!oldGrams.isFinite() || !newGrams.isFinite() || oldGrams <= 0.0 || newGrams <= 0.0) return old
        // 1g 相对常见一份（约 150–300g）会小于 1/20，下限放宽到 1/2000，上限仍防异常放大。
        val ratio = (newGrams / oldGrams).coerceIn(0.0005, 20.0)
        return roundNutrition(scale(old, ratio))
    }

    /** 合并一餐或一天的多项估算。 */
    fun summarize(estimates: List<NutritionEstimate>): MealNutritionSummary {
        if (estimates.isEmpty()) return MealNutritionSummary.EMPTY
        val total = FoodNutrition(
            kcal = estimates.sumOf { finiteNonNeg(it.nutrition.kcal) },
            protein = estimates.sumOf { finiteNonNeg(it.nutrition.protein) },
            fat = estimates.sumOf { finiteNonNeg(it.nutrition.fat) },
            carbs = estimates.sumOf { finiteNonNeg(it.nutrition.carbs) },
            fiber = estimates.sumOf { finiteNonNeg(it.nutrition.fiber) },
            sodium = estimates.sumOf { finiteNonNeg(it.nutrition.sodium) }
        )
        return MealNutritionSummary(
            total = roundNutrition(total),
            kcalMin = round0(estimates.sumOf { finiteNonNeg(it.kcalMin) }),
            kcalMax = round0(estimates.sumOf { finiteNonNeg(it.kcalMax) }),
            exactCount = estimates.count { it.source == NutritionSource.PACKAGED_EXACT },
            calibratedCount = estimates.count { it.source == NutritionSource.LOCAL_TABLE_CALIBRATED },
            itemCount = estimates.size
        )
    }

    /** 校验 4*protein + 9*fat + 4*carbs 与 kcal 的一致性，偏差 >20% 时用宏量重算 kcal。 */
    internal fun enforceMacroConsistency(n: FoodNutrition): FoodNutrition {
        val p = finiteNonNeg(n.protein)
        val f = finiteNonNeg(n.fat)
        val c = finiteNonNeg(n.carbs)
        val rawKcal = finiteNonNeg(n.kcal)
        val macroKcal = p * 4.0 + f * 9.0 + c * 4.0
        val kcal = when {
            macroKcal <= 1.0 -> rawKcal
            rawKcal <= 1.0 -> macroKcal
            abs(rawKcal - macroKcal) / macroKcal > 0.20 -> macroKcal
            else -> rawKcal
        }
        return FoodNutrition(
            kcal = kcal,
            protein = p,
            fat = f,
            carbs = c,
            fiber = finiteNonNeg(n.fiber),
            sodium = finiteNonNeg(n.sodium)
        )
    }

    /**
     * 本地食物表与 AI 估算融合：
     * 差距 ≤35% 时做 60% 本地表 + 40% AI（兼顾实际做法细节）；
     * 差距 >35% 时以本地表 85% 为主，防止模型严重高估或低估。
     */
    private fun reconcile(table: FoodNutrition, ai: FoodNutrition): FoodNutrition {
        val base = table.kcal.coerceAtLeast(10.0)
        val relDiff = abs(ai.kcal - table.kcal) / base
        val wTable = if (relDiff <= 0.35) 0.60 else 0.85
        val wAi = 1.0 - wTable
        fun blend(a: Double, b: Double) = a * wTable + b * wAi
        val blended = FoodNutrition(
            kcal = blend(table.kcal, ai.kcal),
            protein = blend(table.protein, ai.protein),
            fat = blend(table.fat, ai.fat),
            carbs = blend(table.carbs, ai.carbs),
            fiber = if (ai.fiber > 0.0) blend(table.fiber, ai.fiber) else table.fiber,
            sodium = if (ai.sodium > 0.0) blend(table.sodium, ai.sodium) else table.sodium
        )
        return enforceMacroConsistency(blended)
    }

    private fun applyCooking(base: FoodNutrition, grams: Double, foodName: String, cooking: CookingMethod): FoodNutrition {
        if (cooking == CookingMethod.RAW_STEAMED || isAlreadyPreparedDishName(foodName)) return base
        val factor = grams / 100.0
        val addFat = cooking.extraFatPer100g * factor
        val addSodium = cooking.extraSodiumPer100g * factor
        return base.copy(
            kcal = base.kcal + addFat * 9.0,
            fat = base.fat + addFat,
            sodium = base.sodium + addSodium
        )
    }

    private fun isAlreadyPreparedDish(food: MealFood): Boolean {
        if (food.category in PREPARED_CATEGORIES) return true
        // 主食/肉蛋/豆制品里含明显烹调油脂和钠的成品（如炒饭、肉包、香肠、香干、油豆腐）不再二次加油盐
        if (food.per100g.fat >= 4.0 && food.per100g.sodium >= 200.0) return true
        return isAlreadyPreparedDishName(food.name)
    }

    private fun isAlreadyPreparedDishName(name: String): Boolean =
        PREPARED_NAME_MARKERS.any { name.contains(it) }

    private fun isZeroCalDrink(name: String, category: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return false
        if (category in setOf("主食", "蛋白质", "蔬菜", "水果", "零食甜点")) return false
        if (NON_ZERO_DRINK_EXCLUSIONS.any { n.contains(it) && !n.contains("无糖") }) return false
        return ZERO_CAL_DRINK_MARKERS.any { n.contains(it) }
    }

    private fun hasFormConflict(queryNorm: String, foodName: String): Boolean {
        val foodNorm = normalizeName(foodName)
        return FORM_SUFFIX_MARKERS.any { marker ->
            queryNorm.contains(marker) && !foodNorm.contains(marker)
        }
    }

    private fun isCategoryCompatible(food: MealFood, requestedCategory: String, exact: Boolean): Boolean {
        val req = requestedCategory.trim()
        if (req.isEmpty() || req == "其他") return true
        val fc = food.category.trim()
        // 精确命中只在极明显冲突时拦截（如把「黄油」当蔬菜）
        if (exact) return true
        return when (req) {
            "零食甜点" -> fc in setOf("零食", "坚果", "饮品", "快餐", "早餐")
            "水果" -> fc == "水果"
            "蔬菜" -> fc in setOf("蔬菜", "菜品", "汤羹")
            "奶类", "奶饮" -> fc in setOf("乳品", "饮品", "豆制品")
            "主食" -> fc in setOf("主食", "早餐", "快餐", "菜品", "汤羹")
            "蛋白质" -> fc in setOf("肉蛋水产", "豆制品", "菜品", "快餐", "早餐", "汤羹", "坚果")
            else -> true
        }
    }

    private fun stripCookingPrefix(norm: String): String {
        var cur = norm
        for (prefix in COOKING_PREFIXES) {
            if (cur.startsWith(prefix) && cur.length > prefix.length) {
                cur = cur.removePrefix(prefix)
            }
        }
        return cur
    }

    private fun normalizeName(text: String): String = text.lowercase(Locale.ROOT)
        .filterNot { it.isWhitespace() || it in "，。；：、,.!?！？()（）[]【】-_/·" }

    private fun sanitizeGrams(grams: Double?, defaultGrams: Double, min: Double): Double {
        val raw = grams?.takeIf { it.isFinite() && it > 0.0 } ?: defaultGrams
        val safe = if (raw.isFinite() && raw > 0.0) raw else defaultGrams
        return safe.coerceIn(min, 2000.0)
    }

    private fun isPlausible(n: FoodNutrition, allowZero: Boolean): Boolean {
        val vals = listOf(n.kcal, n.protein, n.fat, n.carbs, n.fiber, n.sodium)
        if (vals.any { !it.isFinite() || it < 0.0 }) return false
        if (n.kcal > 4000.0 || n.protein > 300.0 || n.fat > 300.0 || n.carbs > 500.0) return false
        return allowZero || n.kcal > 0.0 || n.protein > 0.0 || n.fat > 0.0 || n.carbs > 0.0
    }

    private fun defaultGramsForCategory(category: String): Double = when (category) {
        "主食" -> 150.0
        "蛋白质" -> 110.0
        "蔬菜" -> 150.0
        "水果" -> 150.0
        "奶类", "奶饮" -> 220.0
        "零食甜点" -> 50.0
        else -> 100.0
    }

    private fun fallbackPer100g(category: String): FoodNutrition = when (category) {
        "主食" -> FoodNutrition(135.0, 3.5, 1.0, 28.0, 1.2, 40.0)
        "蛋白质" -> FoodNutrition(165.0, 19.0, 9.0, 2.0, 0.2, 180.0)
        "蔬菜" -> FoodNutrition(30.0, 2.0, 0.4, 5.0, 2.2, 35.0)
        "水果" -> FoodNutrition(52.0, 0.6, 0.2, 13.0, 2.0, 2.0)
        "奶类", "奶饮" -> FoodNutrition(64.0, 3.2, 3.4, 5.0, 0.0, 45.0)
        "零食甜点" -> FoodNutrition(360.0, 5.0, 16.0, 48.0, 1.8, 220.0)
        else -> FoodNutrition(110.0, 4.0, 4.0, 14.0, 1.0, 120.0)
    }

    private fun scale(n: FoodNutrition, factor: Double): FoodNutrition {
        val f = if (factor.isFinite() && factor >= 0.0) factor.coerceAtMost(1000.0) else 0.0
        return FoodNutrition(
            kcal = finiteNonNeg(n.kcal * f),
            protein = finiteNonNeg(n.protein * f),
            fat = finiteNonNeg(n.fat * f),
            carbs = finiteNonNeg(n.carbs * f),
            fiber = finiteNonNeg(n.fiber * f),
            sodium = finiteNonNeg(n.sodium * f)
        )
    }

    private fun roundNutrition(n: FoodNutrition) = FoodNutrition(
        kcal = round0(n.kcal),
        protein = round1(n.protein),
        fat = round1(n.fat),
        carbs = round1(n.carbs),
        fiber = round1(n.fiber),
        sodium = round0(n.sodium)
    )

    private fun finiteNonNeg(v: Double): Double = if (v.isFinite() && v > 0.0) v.coerceAtMost(1_000_000.0) else 0.0
    private fun round0(v: Double): Double = finiteNonNeg(v).roundToInt().toDouble()
    private fun round1(v: Double): Double = (finiteNonNeg(v) * 10.0).roundToInt() / 10.0
}

/** 整餐或整天的营养汇总。 */
data class MealNutritionSummary(
    val total: FoodNutrition,
    val kcalMin: Double,
    val kcalMax: Double,
    val exactCount: Int,
    val calibratedCount: Int,
    val itemCount: Int
) {
    val hasNutrition: Boolean get() = itemCount > 0 && (total.kcal > 0.0 || total.sodium > 0.0 || exactCount > 0 || calibratedCount > 0)

    companion object {
        val EMPTY = MealNutritionSummary(FoodNutrition.ZERO, 0.0, 0.0, 0, 0, 0)
    }
}
