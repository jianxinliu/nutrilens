package com.nutrilens.engine

/**
 * 配料表的本地规则判断（不依赖 AI）。
 *
 * 依据：
 * - GB 7718-2011 4.1.3.1：配料按加入量递减顺序排列（加入量 ≤2% 的可不按顺序）→ 越靠前占比越大；
 * - GB 7718-2011 4.4.3：建议标示的 8 类致敏物质；
 * - 《中国居民膳食指南（2022）》：添加糖每天不超过 50g、最好 25g 以下；反式脂肪酸每天不超过 2g；成人食盐每天不超过 5g。
 *
 * 只根据“有没有、排第几”做提示，不推断具体含量，也不下“有害/不能吃”的结论。
 */
data class IngredientFlag(
    /** good / info / warn / bad */
    val level: String,
    val title: String,
    val detail: String,
    val source: String = ""
)

data class IngredientInsights(
    val level: String,
    val title: String,
    val summary: String,
    val flags: List<IngredientFlag>,
    /** 致敏物质类别 → 命中的配料 */
    val allergens: Map<String, List<String>>,
    val sugarSources: List<String>,
    val fatSources: List<String>,
    val transFatRisk: List<String>,
    val saltSources: List<String>,
    val sweeteners: List<String>,
    val mainIngredients: List<String>
) {
    companion object {
        val EMPTY = IngredientInsights("unknown", "无法评估", "未识别到配料。", emptyList(), emptyMap(),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}

const val SOURCE_GB7718 = "GB 7718-2011《食品安全国家标准 预包装食品标签通则》"
const val SOURCE_DG2022 = "《中国居民膳食指南（2022）》，中国营养学会"

object IngredientJudge {

    private val SUGAR = listOf(
        "白砂糖", "砂糖", "绵白糖", "蔗糖", "冰糖", "红糖", "黑糖", "赤砂糖", "方糖", "糖粉",
        "果葡糖浆", "高果糖浆", "葡萄糖浆", "麦芽糖浆", "玉米糖浆", "淀粉糖浆", "糖浆", "转化糖",
        "麦芽糖", "葡萄糖", "果糖", "乳糖", "蜂蜜", "枫糖", "炼乳", "浓缩果汁", "果汁浓缩"
    )
    /** 含“糖”但不是添加糖的词（避免误判）。 */
    private val SUGAR_EXCLUDE = listOf("糖醇", "木糖醇", "赤藓糖醇", "山梨糖醇", "麦芽糖醇", "乳糖酶", "低聚", "无糖", "代糖", "糖苷", "三氯蔗糖", "蔗糖脂肪酸酯", "聚葡萄糖", "葡萄糖酸")

    private val TRANS_RISK = listOf(
        "氢化植物油", "部分氢化", "氢化油", "代可可脂", "植脂末", "奶精", "植物奶油", "人造奶油",
        "人造黄油", "起酥油", "麦淇淋", "植物黄油"
    )
    private val FAT = listOf(
        "植物油", "食用植物油", "棕榈油", "棕榈仁油", "椰子油", "大豆油", "菜籽油", "花生油", "玉米油",
        "葵花籽油", "调和油", "猪油", "牛油", "黄油", "奶油", "稀奶油", "可可脂"
    )
    private val SALT = listOf("食用盐", "食盐", "海盐", "精制盐", "盐", "酱油", "生抽", "老抽", "鸡精", "鸡粉", "腌")
    private val SALT_EXCLUDE = listOf("盐酸", "盐水", "无盐", "低钠盐")

    /** GB 7718-2011 4.4.3.1 推荐标示的致敏物质。 */
    private val ALLERGENS: List<Pair<String, List<String>>> = listOf(
        "含麸质谷物" to listOf("小麦", "面粉", "麦芽", "大麦", "黑麦", "燕麦", "麸质", "面筋"),
        "甲壳类" to listOf("虾", "蟹", "龙虾", "甲壳"),
        "鱼类" to listOf("鱼"),
        "蛋类" to listOf("蛋", "鸡蛋", "蛋黄", "蛋白粉", "全蛋"),
        "花生" to listOf("花生"),
        "大豆" to listOf("大豆", "黄豆", "豆粉", "豆浆", "酱油", "大豆卵磷脂", "豆腐"),
        "乳及乳制品" to listOf("乳", "奶", "牛奶", "奶粉", "乳粉", "乳清", "奶酪", "干酪", "黄油", "酪蛋白", "炼乳"),
        "坚果" to listOf("杏仁", "核桃", "腰果", "榛子", "开心果", "碧根果", "夏威夷果", "松子", "巴旦木", "栗")
    )
    /** 名字里带“乳/奶/鱼/蛋”但不是对应过敏原的词。 */
    private val ALLERGEN_EXCLUDE = listOf("乳酸", "乳化剂", "乳化", "乳糖醇", "乳酸钙", "乳酸链球菌素", "椰奶", "椰乳", "燕麦奶", "杏仁奶",
        "鱼腥草", "鱿鱼", "蛋白糖", "蛋白质", "乳酸菌", "可可", "可可脂", "代可可脂", "花生四烯酸", "单双甘油脂肪酸酯")

    fun judge(items: List<IngredientItem>, additives: List<Additive>): IngredientInsights {
        if (items.isEmpty()) return IngredientInsights.EMPTY
        val names = items.map { it.text }
        val nonAdditive = items.filter { it.additives.isEmpty() }.map { it.text }

        fun findIn(list: List<String>, exclude: List<String> = emptyList()): List<Pair<Int, String>> =
            names.mapIndexedNotNull { i, n ->
                val clean = exclude.fold(n) { acc, e -> acc.replace(e, "□") }
                if (list.any { clean.contains(it) }) i to n else null
            }

        val sugar = findIn(SUGAR, SUGAR_EXCLUDE)
        val trans = findIn(TRANS_RISK)
        val fat = findIn(FAT, listOf("代可可脂") + TRANS_RISK).filter { p -> trans.none { it.first == p.first } }
        val salt = findIn(SALT, SALT_EXCLUDE)
        val sweeteners = additives.filter { it.category.startsWith("甜味剂") }.map { it.name }

        val allergens = LinkedHashMap<String, List<String>>()
        for ((cat, words) in ALLERGENS) {
            val hit = names.filter { n ->
                val clean = ALLERGEN_EXCLUDE.fold(n) { acc, e -> acc.replace(e, "□") }
                words.any { clean.contains(it) }
            }
            if (hit.isNotEmpty()) allergens[cat] = hit
        }

        val flags = ArrayList<IngredientFlag>()
        val main = names.take(3)

        // 添加糖
        if (sugar.isNotEmpty()) {
            val first = sugar.first().first
            val list = sugar.joinToString("、") { it.second }
            when {
                first <= 1 -> flags.add(IngredientFlag("bad", "糖排在配料前 ${first + 1} 位",
                    "配料按加入量从多到少排列，${sugar.first().second} 排第 ${first + 1}，说明添加糖是主要成分之一。高糖食品建议少吃，可配合营养成分表的「碳水化合物/糖」一起看。",
                    "$SOURCE_GB7718；$SOURCE_DG2022（添加糖每天不超过 50g，最好 25g 以下）"))
                first <= 2 || sugar.size >= 2 -> flags.add(IngredientFlag("warn",
                    if (sugar.size >= 2) "含 ${sugar.size} 种添加糖" else "糖排在前 3 位",
                    "识别到：$list。多种糖分开写会让每一种看起来都靠后，合起来的量可能并不少。",
                    "$SOURCE_DG2022（添加糖每天不超过 50g，最好 25g 以下）"))
                else -> flags.add(IngredientFlag("info", "含添加糖",
                    "识别到：$list，排位靠后，通常添加量较少。", SOURCE_DG2022))
            }
        }

        // 反式脂肪风险
        if (trans.isNotEmpty()) {
            val list = trans.joinToString("、") { it.second }
            flags.add(IngredientFlag(
                if (trans.any { it.second.contains("氢化") }) "bad" else "warn",
                "含可能带来反式脂肪的油脂",
                "识别到：$list。这类油脂在加工中可能产生反式脂肪酸；请看营养成分表的「反式脂肪（酸）」是否标 0。注意：每 100g 不超过 0.3g 即可标示为 0。",
                "$SOURCE_DG2022（反式脂肪酸每天不超过 2g）；GB 28050-2011《食品安全国家标准 预包装食品营养标签通则》"
            ))
        }
        if (fat.isNotEmpty() && fat.first().first <= 1) {
            flags.add(IngredientFlag("warn", "油脂排在前 2 位",
                "${fat.first().second} 排第 ${fat.first().first + 1}，脂肪和能量可能偏高；${if (fat.any { it.second.contains("棕榈") }) "棕榈油饱和脂肪比例较高。" else ""}",
                "$SOURCE_GB7718；$SOURCE_DG2022（烹调油每天 25–30g）"))
        }

        // 盐
        if (salt.isNotEmpty()) {
            val first = salt.first()
            if (first.first <= 2) flags.add(IngredientFlag("warn", "盐/酱类排在前 3 位",
                "${first.second} 排第 ${first.first + 1}，钠含量可能较高，请结合营养成分表的「钠」看。",
                "$SOURCE_DG2022（成人每天食盐不超过 5g）"))
        }

        // 甜味剂
        if (sweeteners.isNotEmpty()) {
            flags.add(IngredientFlag("info", "含甜味剂",
                "识别到：${sweeteners.joinToString("、")}。按 GB 2760 合规使用通常安全，但会让人习惯甜味；WHO 2023 年指南不建议把非糖甜味剂作为控制体重的手段。",
                "$SOURCE_GB；WHO. Use of non-sugar sweeteners: WHO guideline. 2023"))
        }

        // 添加剂数量
        val caution = additives.filter { it.risk == AdditiveRisk.CAUTION }
        if (caution.isNotEmpty()) {
            flags.add(IngredientFlag("warn", "有需要留意的添加剂",
                "${caution.joinToString("、") { it.name }}：合规使用时风险可控，但建议这类食品不要天天吃。", SOURCE_GB))
        }
        if (additives.size >= 6) {
            flags.add(IngredientFlag("info", "添加剂种类较多（${additives.size} 种）",
                "种类多不等于不安全，但通常说明加工程度较高。", SOURCE_GB))
        }

        // 致敏物质
        if (allergens.isNotEmpty()) {
            flags.add(IngredientFlag("info", "含致敏物质：${allergens.keys.joinToString("、")}",
                "对这些食物过敏的人请勿食用；包装上的「过敏原信息/可能含有」提示也要一并看。", SOURCE_GB7718))
        }

        // 配料简单
        val simple = items.size <= 5 && sugar.isEmpty() && trans.isEmpty() && additives.size <= 1 &&
            (salt.isEmpty() || salt.first().first > 2)
        if (simple) {
            flags.add(0, IngredientFlag("good", "配料简单",
                "共 ${items.size} 种配料，未见添加糖、可疑油脂${if (additives.isEmpty()) "和食品添加剂" else "，添加剂很少"}。",
                SOURCE_GB7718))
        }

        // 百分比标示（如「姜黄（添加量46%）」）
        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*[%％]")
        val withPct = names.mapNotNull { n -> pct.find(n)?.let { n } }
        if (withPct.isNotEmpty()) {
            flags.add(IngredientFlag("info", "标示了含量", "包装标示：${withPct.joinToString("、")}。", SOURCE_GB7718 + "（强调某配料时须标示其添加量或含量）"))
        }

        val bad = flags.count { it.level == "bad" }
        val warn = flags.count { it.level == "warn" }
        val (level, title, summary) = when {
            bad > 0 -> Triple("bad", "配料不太理想",
                flags.filter { it.level == "bad" }.joinToString("；") { it.title } + "。建议少吃，并结合营养成分表看实际含量。")
            warn > 0 -> Triple("warn", "需要注意",
                flags.filter { it.level == "warn" }.joinToString("；") { it.title } + "。适量食用。")
            simple -> Triple("good", "配料干净",
                "配料简单，主要是：${main.joinToString("、")}。具体营养还要看营养成分表。")
            else -> Triple("good", "配料无明显问题",
                "未发现排位靠前的糖、盐、可疑油脂。主要配料：${main.joinToString("、")}。")
        }

        return IngredientInsights(
            level = level, title = title, summary = summary, flags = flags, allergens = allergens,
            sugarSources = sugar.map { it.second }, fatSources = fat.map { it.second },
            transFatRisk = trans.map { it.second }, saltSources = salt.map { it.second },
            sweeteners = sweeteners, mainIngredients = (if (nonAdditive.isNotEmpty()) nonAdditive else names).take(3)
        )
    }
}
