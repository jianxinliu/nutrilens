package com.nutrilens.engine

/**
 * 餐食里的一个食物项：名称与大致分类，外加可选的属性标签提示。
 *
 * [tagHints] 来自识别模型对「做法/加工方式」的判断（如油炸、腌制、含糖），它比只靠菜名关键词更准；
 * 结构引擎会把它与本地规则推断的标签合并使用。这里仍然不含任何营养或份量数值。
 */
data class DietFood(
    val name: String,
    val category: String,
    val tagHints: Set<FoodTag> = emptySet(),
    /** 做法 key（steamed/stir_fry/braised/fried），用于判断油盐与升糖；未知为 null。 */
    val cooking: String? = null
) {
    init { require(name.isNotBlank()) { "food name must not be blank" } }
}

/** 一天里的一餐。 */
data class DietMeal(val mealType: String, val eatenAt: Long, val foods: List<DietFood>)

/** 单个膳食维度的判断结果。 */
enum class DietStatus { GOOD, INFO, WARN }

/**
 * 膳食结构的一个维度。detail 是「当天实际看到了什么」，advice 是「指南怎么建议」，
 * 两者分开，避免把标准当成对用户的实际测量。
 */
data class DietDimension(
    val id: String,
    val title: String,
    val status: DietStatus,
    val detail: String,
    val advice: String
)

/** 膳食指南里的特定人群。用户命中其中一类时追加针对性关注点。 */
enum class SpecialGroup { PREGNANCY, LACTATION, ELDERLY, CHILD, TEEN, VEGETARIAN }

/** 一天的膳食结构评估结果。不含任何热量或营养素数值。 */
data class DietDayReport(
    val foodKinds: Int,
    val foodKindTarget: Int,
    val dimensions: List<DietDimension>,
    /** 命中特定人群时追加的关注点（与常规 10 个维度分开，便于界面单列）。 */
    val special: List<DietDimension> = emptyList(),
    /** 针对需注意维度给出的「今天怎么补」简短可执行建议（本地规则，不含数值）。 */
    val tips: List<String> = emptyList(),
    /** 评估的是今天还是过去某天，决定文案说「今天」还是「这天」。 */
    val isToday: Boolean = true,
    /** 记录到的正餐（早、午、晚）顿数。 */
    val mainMealCount: Int = 0,
    /**
     * 过去某天的正餐不足 [DietQuality.COMPLETE_DAY_MAIN_MEALS] 顿：缺这缺那多半是没记，
     * 所以各维度不判「需补」，周级汇总也不计入。只在调用方打开开关时判断，今天不按这条判断。
     */
    val recordIncomplete: Boolean = false
) {
    val warnCount: Int get() = dimensions.count { it.status == DietStatus.WARN }
    val hasWarn: Boolean get() = warnCount > 0
    val specialWarnCount: Int get() = special.count { it.status == DietStatus.WARN }

    /** 一句话摘要：先给结论，再点出最值得注意的一点。 */
    val summary: String
        get() {
            if (foodKinds == 0) return if (isToday) "今天还没有记录，先记一餐看看结构吧。" else "这天没有记录。"
            if (recordIncomplete) {
                val recorded = if (mainMealCount == 0) "只记了加餐" else "只记了 $mainMealCount 顿正餐"
                return "这天${recorded}，记录不全，不逐项评估。"
            }
            val head = "${if (isToday) "今天" else "这天"}吃了 $foodKinds 种食物。"
            val warn = dimensions.firstOrNull { it.status == DietStatus.WARN }
            if (warn != null) return head + warn.detail
            val info = dimensions.firstOrNull { it.status == DietStatus.INFO && it.id != DietQuality.ID_DIVERSITY }
            return head + (info?.detail ?: "结构基本齐全，继续保持。")
        }
}

/**
 * 从食物名称与粗分类推导「属性标签」，供膳食结构评估使用。
 *
 * 之所以放在本地规则里而不是让模型输出：标签要每次口径一致、可复现、可单测，
 * 模型只负责识别食物，判断交给确定性规则。规则按「先具体后宽泛」的顺序匹配。
 */
object FoodTagger {

    private val DARK_VEG = listOf(
        "菠菜", "油菜", "青菜", "小白菜", "芥蓝", "西兰花", "西蓝花", "胡萝卜",
        "番茄", "西红柿", "南瓜", "紫甘蓝", "苋菜", "韭菜", "青椒", "彩椒", "茄子",
        "秋葵", "空心菜", "豆苗", "西洋菜", "茼蒿", "红萝卜"
    )
    private val VEG = listOf(
        "蔬", "菜", "菌", "菇", "萝卜", "黄瓜", "冬瓜", "丝瓜", "苦瓜", "莲藕",
        "藕", "豆角", "四季豆", "芹菜", "洋葱", "莴笋", "竹笋", "芦笋", "木耳", "海带", "紫菜"
    )
    private val FRUIT = listOf(
        "水果", "苹果", "香蕉", "橙", "橘", "葡萄", "西瓜", "梨", "桃", "莓", "柚",
        "荔枝", "芒果", "猕猴桃", "火龙果", "菠萝", "龙眼", "樱桃", "哈密瓜", "柠檬", "蓝莓"
    )
    private val WHOLE_GRAIN = listOf(
        "全麦", "全谷", "燕麦", "糙米", "杂粮", "玉米", "小米", "荞麦", "黑米", "薏米",
        "紫米", "高粱", "藜麦", "红豆", "绿豆", "黑豆", "麦片"
    )
    private val REFINED_GRAIN = listOf(
        "米饭", "白米", "白饭", "馒头", "面条", "拉面", "面包", "粥", "饼", "粉", "年糕",
        "饺子", "包子", "花卷", "油条", "米线", "河粉", "粉丝", "汤圆", "饭", "面"
    )
    private val POTATO = listOf("红薯", "紫薯", "土豆", "马铃薯", "山药", "芋头", "薯")
    private val DAIRY = listOf("牛奶", "酸奶", "奶酪", "芝士", "奶油", "奶", "乳")
    private val SOY = listOf("豆腐", "豆浆", "豆干", "腐竹", "素鸡", "黄豆", "豆皮", "豆花", "毛豆")
    private val NUTS = listOf("花生", "核桃", "杏仁", "腰果", "瓜子", "芝麻", "坚果", "开心果", "榛子", "巴旦木", "松子")
    private val EGG = listOf("蛋", "鸡蛋", "鸭蛋", "蛋羹", "蒸蛋", "鹌鹑蛋")
    private val POULTRY = listOf("鸡", "鸭", "鹅", "鸽")
    private val FISH = listOf("鱼", "虾", "蟹", "贝", "蛤", "鱿鱼", "三文鱼", "鳕鱼", "牡蛎", "扇贝")
    private val RED_MEAT = listOf("猪", "牛", "羊", "肉")
    private val PROCESSED_MEAT = listOf("香肠", "火腿", "培根", "腊肠", "腊肉", "午餐肉", "热狗", "肉干", "肉脯", "贡丸")
    // 只认明确油炸/煎炸制品；不放「煎」——煎蛋、煎饺等日常轻烹也会误伤。
    private val FRIED = listOf("炸", "油条", "薯条", "薯片", "天妇罗", "酥炸", "麻花", "春卷", "油炸")
    // 不放单独的「咸」——咸味炒菜、咸鸭蛋也会误伤；保留腌制/酱腌类明确词。
    private val PICKLED_SALTED = listOf("腌", "酱菜", "榨菜", "泡菜", "腊", "卤", "咸鱼", "梅干菜", "酸菜", "腌制")
    private val SUGARY_DRINK = listOf("奶茶", "果汁", "可乐", "雪碧", "汽水", "含糖", "饮料", "蜂蜜", "糖水", "酸梅汤", "果茶")
    private val DESSERT = listOf("蛋糕", "饼干", "甜点", "冰淇淋", "雪糕", "糖果", "巧克力", "布丁", "蛋挞", "派", "泡芙", "甜甜圈", "糖")

    private fun hits(text: String, words: List<String>) = words.any { text.contains(it) }

    /** 依据名称与分类推断属性标签（集合，可能为空）。 */
    fun tags(name: String, category: String): Set<FoodTag> {
        val n = name.trim()
        val tags = LinkedHashSet<FoodTag>()

        // 加工与烹饪方式：与食材本身独立，先判断，便于提示油盐糖。
        if (hits(n, FRIED)) tags += FoodTag.FRIED
        if (hits(n, PICKLED_SALTED)) tags += FoodTag.PICKLED_SALTED
        if (hits(n, PROCESSED_MEAT)) tags += FoodTag.PROCESSED_MEAT
        if (hits(n, SUGARY_DRINK)) tags += FoodTag.SUGARY_DRINK
        if (hits(n, DESSERT)) tags += FoodTag.DESSERT

        // 主食类
        if (hits(n, WHOLE_GRAIN)) tags += FoodTag.WHOLE_GRAIN
        if (hits(n, POTATO)) tags += FoodTag.POTATO
        if (hits(n, REFINED_GRAIN)) tags += FoodTag.REFINED_GRAIN

        // 蔬菜
        if (hits(n, DARK_VEG)) tags += FoodTag.DARK_VEG
        if (hits(n, VEG)) tags += FoodTag.VEG

        // 水果、奶、豆、坚果
        if (hits(n, FRUIT)) tags += FoodTag.FRUIT
        if (hits(n, DAIRY)) tags += FoodTag.DAIRY
        if (hits(n, SOY)) tags += FoodTag.SOY
        if (hits(n, NUTS)) tags += FoodTag.NUTS

        // 蛋白来源
        if (hits(n, EGG)) tags += FoodTag.EGG
        if (hits(n, FISH)) tags += FoodTag.FISH
        if (hits(n, POULTRY)) tags += FoodTag.POULTRY
        if (hits(n, RED_MEAT)) tags += FoodTag.RED_MEAT

        // 名称判不出来时，用分类兜底，保证结构评估不至于完全漏判。
        if (tags.none { it in INGREDIENT_TAGS }) {
            when (category.trim()) {
                "蔬菜" -> tags += FoodTag.VEG
                "水果" -> tags += FoodTag.FRUIT
                "奶类", "奶饮" -> tags += FoodTag.DAIRY
                "蛋白质" -> tags += FoodTag.RED_MEAT
                "主食" -> tags += FoodTag.REFINED_GRAIN
            }
        }
        return tags
    }

    private val INGREDIENT_TAGS = setOf(
        FoodTag.WHOLE_GRAIN, FoodTag.REFINED_GRAIN, FoodTag.POTATO, FoodTag.DARK_VEG,
        FoodTag.VEG, FoodTag.FRUIT, FoodTag.DAIRY, FoodTag.SOY, FoodTag.NUTS,
        FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT
    )
}

/** 食物属性标签。 */
enum class FoodTag {
    WHOLE_GRAIN, REFINED_GRAIN, POTATO,
    DARK_VEG, VEG, FRUIT,
    DAIRY, SOY, NUTS,
    EGG, FISH, POULTRY, RED_MEAT,
    PROCESSED_MEAT, FRIED, PICKLED_SALTED, SUGARY_DRINK, DESSERT;

    /** 供外部（如识别模型输出的字符串）映射到标签；未知或空返回 null。 */
    fun key(): String = name.lowercase()

    companion object {
        private val BY_KEY = entries.associateBy { it.key() }
        fun fromKey(raw: String?): FoodTag? = raw?.trim()?.lowercase()?.let { BY_KEY[it] }
    }
}

/**
 * 从本地记忆判断用户是否属于膳食指南的特定人群。
 * 只读取「个人信息 / 身体阶段 / 饮食限制」三类，避免把家人信息误当成用户本人。
 */
object DietGroupRules {

    private val PREGNANT_WORDS = listOf("孕期", "怀孕", "孕妇", "妊娠", "备孕")
    private val LACTATION_WORDS = listOf("哺乳", "母乳", "喂奶", "哺乳期")
    private val VEG_WORDS = listOf("素食", "吃素", "全素", "蛋奶素", "vegan", "vegetarian")
    private val AGE_REGEX = Regex("(\\d{1,3})\\s*(?:周)?岁")

    private val ORDERED = listOf(
        SpecialGroup.PREGNANCY, SpecialGroup.LACTATION, SpecialGroup.ELDERLY,
        SpecialGroup.CHILD, SpecialGroup.TEEN, SpecialGroup.VEGETARIAN
    )

    fun label(g: SpecialGroup): String = when (g) {
        SpecialGroup.PREGNANCY -> "孕期"
        SpecialGroup.LACTATION -> "哺乳期"
        SpecialGroup.ELDERLY -> "老年人"
        SpecialGroup.CHILD -> "儿童"
        SpecialGroup.TEEN -> "青少年"
        SpecialGroup.VEGETARIAN -> "素食"
    }

    fun detect(entries: List<MemoryEntry>): Set<SpecialGroup> {
        val groups = LinkedHashSet<SpecialGroup>()
        entries.forEach { e ->
            val text = e.content
            when (e.category) {
                MemoryCategory.STAGE -> {
                    if (PREGNANT_WORDS.any { text.contains(it) }) groups += SpecialGroup.PREGNANCY
                    if (LACTATION_WORDS.any { text.contains(it) }) groups += SpecialGroup.LACTATION
                }
                MemoryCategory.PROFILE -> {
                    AGE_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { age ->
                        when {
                            age >= 65 -> groups += SpecialGroup.ELDERLY
                            age in 12..17 -> groups += SpecialGroup.TEEN
                            age in 1..11 -> groups += SpecialGroup.CHILD
                        }
                    }
                    if (PREGNANT_WORDS.any { text.contains(it) }) groups += SpecialGroup.PREGNANCY
                    if (LACTATION_WORDS.any { text.contains(it) }) groups += SpecialGroup.LACTATION
                }
                MemoryCategory.DIET -> if (VEG_WORDS.any { text.contains(it, ignoreCase = true) }) groups += SpecialGroup.VEGETARIAN
            }
        }
        return groups
    }

    fun ordered(groups: Set<SpecialGroup>): List<SpecialGroup> = ORDERED.filter { it in groups }
}

/**
 * 膳食结构评估：按《中国居民膳食指南（2022）》的核心建议，把一天的食物归到几个结构维度上，
 * 只判断「有没有 / 是否单一 / 是否偏多」，不估算个人热量与营养素克数。
 *
 * 纯函数、不依赖 Android，便于单测，也保证同一份记录每次评估口径一致。
 * 各维度的 advice 是标准表述（参考 2022 版指南），具体数值以指南原文为准。
 */
object DietQuality {

    const val ID_DIVERSITY = "diversity"
    const val ID_VEG_FRUIT = "veg_fruit"
    const val ID_DAIRY_SOY_NUTS = "dairy_soy_nuts"
    const val ID_WHOLE_GRAIN = "whole_grain"
    const val ID_PROTEIN = "protein"
    const val ID_OIL_SALT = "oil_salt"
    const val ID_SUGAR = "sugar"
    const val ID_GLYCEMIC = "glycemic"
    const val ID_REGULARITY = "regularity"
    const val ID_WATER = "water"

    const val FOOD_KIND_TARGET = 12

    /** 过去某天至少记了这么多顿正餐，才把它当作记录完整的一天来评估和算日均。 */
    const val COMPLETE_DAY_MAIN_MEALS = 2

    private const val WATER_TARGET_ML = 1500
    private const val WATER_LOW_ML = 800

    private val MAIN_MEALS = listOf("早餐", "午餐", "晚餐")

    private class Facts(val tagSets: List<Set<FoodTag>>) {
        fun any(vararg tags: FoodTag) = tagSets.any { s -> tags.any { it in s } }
        fun count(vararg tags: FoodTag) = tagSets.count { s -> tags.any { it in s } }
    }

    /**
     * 评估一天的膳食结构。
     *
     * [now] 非空表示「这一天就是今天、而且还没过完」：规律进餐只按已经过了用餐时间的正餐判断，
     * 还没到时间的餐次既不算漏餐也不用来下结论。历史日期或完整一天传 null，文案说「这天」。
     *
     * [flagIncompleteRecord] 为 true 且 [now] 为空时，正餐不足 [COMPLETE_DAY_MAIN_MEALS] 顿的日子
     * 标为记录不全（见 [DietDayReport.recordIncomplete]），记到的饮水很少时也只标「留意」。
     * 默认关闭：调用方传 null 时未必是过去的日子，也可能是它认定的完整一天，
     * 只有周报这类明确在看「过去几天」的调用方才打开。
     */
    fun analyzeDay(
        meals: List<DietMeal>,
        waterMl: Int = 0,
        groups: Set<SpecialGroup> = emptySet(),
        now: Long? = null,
        flagIncompleteRecord: Boolean = false
    ): DietDayReport {
        val isToday = now != null
        val day = if (isToday) "今天" else "这天"
        if (meals.isEmpty()) {
            return DietDayReport(
                foodKinds = 0,
                foodKindTarget = FOOD_KIND_TARGET,
                dimensions = listOf(
                    DietDimension(
                        ID_DIVERSITY, "食物多样性", DietStatus.INFO,
                        if (isToday) "今天还没有记录。" else "这天没有记录。", "每天 12 种以上、每周 25 种以上"
                    )
                ),
                isToday = isToday
            )
        }

        val foods = meals.flatMap { it.foods }
        val kinds = foods.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct().size
        val facts = Facts(foods.map { FoodTagger.tags(it.name, it.category) + it.tagHints })

        val dims = ArrayList<DietDimension>()
        dims += diversity(kinds, isToday)
        dims += vegFruit(facts.any(FoodTag.DARK_VEG, FoodTag.VEG), facts.any(FoodTag.DARK_VEG), facts.any(FoodTag.FRUIT))
        dims += dairySoyNuts(facts.any(FoodTag.DAIRY), facts.any(FoodTag.SOY), facts.any(FoodTag.NUTS), day)
        dims += wholeGrain(facts.any(FoodTag.WHOLE_GRAIN, FoodTag.POTATO), facts.any(FoodTag.REFINED_GRAIN), day)
        dims += protein(facts.count(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY), facts.any(FoodTag.PROCESSED_MEAT), day)
        dims += oilSalt(foods, facts)
        dims += sugar(facts.any(FoodTag.SUGARY_DRINK, FoodTag.DESSERT), day)
        val glycemic = GlycemicRules.assess(meals)
        // GlycemicRules 的文案按当天写成「今天…」，评估过去的日子时换成「这天」。
        val glycemicDetail = if (isToday) glycemic.detail else glycemic.detail.replace("今天", "这天")
        dims += DietDimension(ID_GLYCEMIC, "升糖倾向", glycemic.status, glycemicDetail, glycemic.advice)
        dims += regularity(meals, now)
        dims += water(waterMl, isToday, logMayBePartial = flagIncompleteRecord && !isToday)

        val mainCount = mainMealCount(meals)
        val incomplete = flagIncompleteRecord && !isToday && mainCount < COMPLETE_DAY_MAIN_MEALS
        val special = specialDimensions(facts, groups)
        return DietDayReport(
            foodKinds = kinds,
            foodKindTarget = FOOD_KIND_TARGET,
            dimensions = if (incomplete) dims.map(::withoutWarn) else dims,
            special = if (incomplete) special.map(::withoutWarn) else special,
            tips = if (incomplete) emptyList() else tipsFor(dims),
            isToday = isToday,
            mainMealCount = mainCount,
            recordIncomplete = incomplete
        )
    }

    /** 记录到的正餐（早、午、晚）顿数，同一餐次记了多条只算一顿。 */
    fun mainMealCount(meals: List<DietMeal>): Int {
        val types = meals.map { it.mealType.trim() }.toSet()
        return MAIN_MEALS.count { it in types }
    }

    /** 记录不全时，把「需补」降为「留意」：说明里的事实保留，但不据此下缺口结论。 */
    private fun withoutWarn(d: DietDimension): DietDimension =
        if (d.status == DietStatus.WARN) d.copy(status = DietStatus.INFO) else d

    /** 把需注意的维度翻译成「今天可以这样补」的短句，最多 3 条。 */
    private fun tipsFor(dims: List<DietDimension>): List<String> {
        val map = mapOf(
            ID_DIVERSITY to "再加 1–2 样不同食物（水果、坚果等），凑够 12 种",
            ID_VEG_FRUIT to "加一份深色蔬菜或一份水果",
            ID_DAIRY_SOY_NUTS to "补一杯奶、一份豆制品或一小把坚果",
            ID_WHOLE_GRAIN to "主食里换一份全谷杂粮或薯类",
            ID_PROTEIN to "蛋白换成鱼、禽、蛋或豆制品，少选加工肉",
            ID_OIL_SALT to "下一餐清淡些，少油炸、少腌制",
            ID_SUGAR to "含糖饮料换成白水或无糖茶",
            ID_GLYCEMIC to "主食掺点糙米、燕麦或杂豆，先吃菜和蛋白",
            ID_REGULARITY to "尽量按点吃三餐，别漏餐",
            ID_WATER to "记得补水，一天 1500 ml 左右"
        )
        return dims.filter { it.status == DietStatus.WARN }.mapNotNull { map[it.id] }.take(3)
    }

    private fun specialDimensions(facts: Facts, groups: Set<SpecialGroup>): List<DietDimension> {
        if (groups.isEmpty()) return emptyList()
        val out = ArrayList<DietDimension>()
        for (g in DietGroupRules.ordered(groups)) {
            when (g) {
                SpecialGroup.PREGNANCY -> {
                    val dairy = facts.any(FoodTag.DAIRY)
                    val ironRich = facts.any(FoodTag.DARK_VEG, FoodTag.RED_MEAT, FoodTag.POULTRY, FoodTag.FISH, FoodTag.EGG)
                    out += DietDimension(
                        "g_pregnancy_nutrition", "孕期营养重点",
                        if (dairy && ironRich) DietStatus.GOOD else DietStatus.INFO,
                        listOf(
                            if (dairy) "有奶类可补钙" else "奶类偏少",
                            if (ironRich) "有深色蔬菜或肉蛋鱼可补叶酸、铁" else "深色蔬菜和肉蛋鱼偏少"
                        ).joinToString("，") + "。",
                        "孕中晚期每天奶类 300–500g、鱼禽蛋瘦肉 150–200g，注意叶酸、铁、钙、碘；少咖啡因和含糖饮料"
                    )
                    out += DietDimension(
                        "g_pregnancy_safety", "孕期饮食安全", DietStatus.INFO,
                        "注意食材新鲜、彻底煮熟。",
                        "避免生食、未煮熟的肉蛋和生冷海鲜，少吃高汞鱼类，不饮酒"
                    )
                }
                SpecialGroup.LACTATION -> {
                    val enough = facts.any(FoodTag.DAIRY) && facts.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY)
                    out += DietDimension(
                        "g_lactation", "哺乳期营养",
                        if (enough) DietStatus.GOOD else DietStatus.INFO,
                        if (enough) "奶类和优质蛋白都有，注意补水。" else "可增加奶类、鱼蛋瘦肉等优质蛋白。",
                        "哺乳期增加优质蛋白与饮水（每天约 +500ml），奶类 300–500g，注意 DHA、钙和铁"
                    )
                }
                SpecialGroup.ELDERLY -> {
                    val protein = facts.count(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY)
                    out += DietDimension(
                        "g_elderly", "老年人膳食",
                        when {
                            protein >= 2 -> DietStatus.GOOD
                            protein == 1 -> DietStatus.INFO
                            else -> DietStatus.WARN
                        },
                        if (protein >= 2) "优质蛋白来源较多，不错。" else "优质蛋白偏少，注意补充。",
                        "老年人保证优质蛋白（鱼禽蛋瘦肉、奶、豆），食物细软易咀嚼，少盐少油，注意钙和维生素D，避免过度节食"
                    )
                }
                SpecialGroup.CHILD -> out += DietDimension(
                    "g_child", "儿童膳食", DietStatus.INFO,
                    "按孩子年龄调整份量。",
                    "保证奶类、蛋、瘦肉和蔬果，少含糖饮料和零食，三餐规律"
                )
                SpecialGroup.TEEN -> out += DietDimension(
                    "g_teen", "青少年膳食", DietStatus.INFO,
                    "生长发育期，能量和营养需求高。",
                    "保证钙、铁和优质蛋白，多吃蔬果，少含糖饮料，早餐要吃好"
                )
                SpecialGroup.VEGETARIAN -> {
                    val balanced = facts.any(FoodTag.SOY) && facts.any(FoodTag.WHOLE_GRAIN, FoodTag.POTATO)
                    out += DietDimension(
                        "g_vegetarian", "素食搭配",
                        if (balanced) DietStatus.GOOD else DietStatus.INFO,
                        if (balanced) "有大豆制品和全谷，搭配不错。" else "注意大豆制品和全谷的搭配。",
                        "素食以大豆制品和全谷物互补，注意补充铁、锌、维生素B12 和钙"
                    )
                }
            }
        }
        return out
    }

    private fun diversity(kinds: Int, isToday: Boolean): DietDimension {
        val status = when {
            kinds >= FOOD_KIND_TARGET -> DietStatus.GOOD
            kinds >= 6 -> DietStatus.INFO
            else -> DietStatus.WARN
        }
        val detail = when {
            status == DietStatus.GOOD -> "${if (isToday) "今天" else "这天"}吃了 $kinds 种食物，种类够丰富。"
            isToday -> "今天只吃了 $kinds 种食物，可以再多添几样。"
            else -> "这天只吃了 $kinds 种食物，种类偏少。"
        }
        return DietDimension(ID_DIVERSITY, "食物多样性", status, detail, "每天 12 种以上、每周 25 种以上")
    }

    private fun vegFruit(hasVeg: Boolean, hasDark: Boolean, hasFruit: Boolean): DietDimension {
        val status = when {
            !hasVeg && !hasFruit -> DietStatus.WARN
            !hasVeg || !hasFruit -> DietStatus.INFO
            else -> DietStatus.GOOD
        }
        val detail = when {
            hasDark && hasFruit -> "有蔬菜且含深色蔬菜，也有水果。"
            hasDark -> "有蔬菜且含深色蔬菜，但没记录到水果。"
            hasVeg && hasFruit -> "有蔬菜和水果，但没看到深色蔬菜。"
            hasVeg -> "有蔬菜，但没看到深色蔬菜，也没记录到水果。"
            hasFruit -> "有水果，但没记录到蔬菜。"
            else -> "没记录到蔬菜和水果。"
        }
        return DietDimension(ID_VEG_FRUIT, "蔬菜与水果", status, detail, "每天蔬菜 300–500g（深色占一半）、水果 200–350g")
    }

    private fun dairySoyNuts(hasDairy: Boolean, hasSoy: Boolean, hasNuts: Boolean, day: String): DietDimension {
        val count = listOf(hasDairy, hasSoy, hasNuts).count { it }
        val status = when {
            count >= 2 -> DietStatus.GOOD
            count == 1 -> DietStatus.INFO
            else -> DietStatus.WARN
        }
        val present = buildList {
            if (hasDairy) add("奶类")
            if (hasSoy) add("大豆制品")
            if (hasNuts) add("坚果")
        }
        val detail = if (present.isEmpty()) "${day}没有奶类、大豆或坚果。" else "${day}有${present.joinToString("、")}。"
        return DietDimension(ID_DAIRY_SOY_NUTS, "奶类·大豆·坚果", status, detail, "每天奶及奶制品 300–500g，大豆和坚果 25–35g")
    }

    private fun wholeGrain(hasWhole: Boolean, hasRefined: Boolean, day: String): DietDimension {
        val status = if (hasWhole) DietStatus.GOOD else DietStatus.INFO
        val detail = when {
            hasWhole -> "主食里有全谷物或薯类，比纯精制主食更好。"
            hasRefined -> "主食以精制米面为主，可以掺点杂粮或薯类。"
            else -> "${day}没记录到明显的主食。"
        }
        return DietDimension(ID_WHOLE_GRAIN, "全谷与薯类", status, detail, "全谷物和杂豆 50–150g，薯类 50–100g")
    }

    private fun protein(sources: Int, hasProcessed: Boolean, day: String): DietDimension {
        val status = when {
            hasProcessed -> DietStatus.WARN
            sources >= 2 -> DietStatus.GOOD
            else -> DietStatus.INFO
        }
        val detail = when {
            hasProcessed -> "有加工肉（香肠、火腿、腊肉等），建议少吃。"
            sources >= 2 -> "优质蛋白来源有 $sources 种，比较多样。"
            sources == 1 -> "蛋白来源比较单一，可以换着吃。"
            else -> "${day}没记录到明显的蛋白来源。"
        }
        return DietDimension(ID_PROTEIN, "鱼禽蛋瘦肉", status, detail, "鱼、禽、蛋、瘦肉适量，少加工肉")
    }

    private fun oilSalt(foods: List<DietFood>, facts: Facts): DietDimension {
        val offenders = ArrayList<String>()
        var score = 0
        foods.forEachIndexed { i, f ->
            val s = facts.tagSets[i]
            // 炸与腌各计 1；单次出现只提示，≥2 次才标「注意」，避免一顿煎炸或一份酱菜就整日告警。
            // 做法为红烧/油炸时同样计入：名称里没有「炸」或「腌」的红烧肉、干锅菜，油其实不少。
            val method = CookingMethod.fromKey(f.cooking)
            val oily = FoodTag.FRIED in s || method == CookingMethod.DEEP_FRIED || method == CookingMethod.BRAISED
            val salty = FoodTag.PICKLED_SALTED in s
            if (oily || salty) {
                score += 1
                offenders += f.name
            }
        }
        val status = when {
            score >= 2 -> DietStatus.WARN
            score == 1 -> DietStatus.INFO
            else -> DietStatus.GOOD
        }
        val detail = if (offenders.isNotEmpty()) "偏油或偏咸的：${offenders.distinct().joinToString("、")}。"
        else "没看到明显的油炸或腌制做法。"
        return DietDimension(ID_OIL_SALT, "油盐倾向", status, detail, "少盐少油，每天盐 <5g、油 25–30g，少油炸腌制")
    }

    private fun sugar(hasSugar: Boolean, day: String): DietDimension {
        val status = if (hasSugar) DietStatus.WARN else DietStatus.GOOD
        val detail = if (hasSugar) "${day}有含糖饮料或甜点。" else "没看到含糖饮料或甜点。"
        return DietDimension(ID_SUGAR, "添加糖", status, detail, "添加糖每天 <25–50g，少含糖饮料和甜点")
    }

    private fun regularity(meals: List<DietMeal>, now: Long?): DietDimension {
        val types = meals.map { it.mealType.trim() }.toSet()
        val mainCount = MAIN_MEALS.count { it in types }
        val spanHours = if (meals.size < 2) 0L else {
            val times = meals.map { it.eatenAt }
            (times.maxOrNull()!! - times.minOrNull()!!) / 3_600_000L
        }
        if (now != null) return partialDayRegularity(meals, types, now)

        val status = when {
            mainCount >= 3 -> DietStatus.GOOD
            mainCount == 2 -> DietStatus.INFO
            else -> DietStatus.WARN
        }
        // 走到这里说明 now 为空，评估的是过去的日子。
        val detail = if (spanHours > 0) "这天记录了 ${meals.size} 餐，三主餐覆盖 $mainCount 餐，跨约 $spanHours 小时。"
        else "这天记录了 ${meals.size} 餐，三主餐覆盖 $mainCount 餐。"
        return DietDimension(ID_REGULARITY, "规律进餐", status, detail, "三餐规律，定时定量")
    }

    /**
     * 今天还没过完时的规律判断：只拿「已经过了用餐时间」的正餐当分母，
     * 还没过用餐时间的餐次（例如中午看晚餐）不参与判断，也不会被说成没吃。
     */
    private fun partialDayRegularity(meals: List<DietMeal>, types: Set<String>, now: Long): DietDimension {
        val phase = MealClock.phaseOf(now)
        val due = phase.dueMainMeals
        val coveredDue = due.count { it in types }
        val status = when {
            due.isEmpty() -> DietStatus.INFO
            coveredDue >= due.size -> DietStatus.GOOD
            coveredDue == due.size - 1 -> DietStatus.INFO
            else -> DietStatus.WARN
        }
        val recorded = MAIN_MEALS.filter { it in types }
        val parts = ArrayList<String>()
        parts += "现在 ${MealClock.timeLabel(now)}（${phase.label}）"
        parts += if (recorded.isEmpty()) "今天记录 ${meals.size} 餐，还没记录正餐" else "今天已记录${recorded.joinToString("、")}"
        val missing = due.filter { it !in types }
        if (missing.isNotEmpty()) parts += "${missing.joinToString("、")}已过用餐时间还没记录"
        // 提前吃了的餐次已经列在「已记录」里，不算进「还没到时候」。
        val notYet = phase.upcomingMainMeals.filter { it !in types }
        if (notYet.isNotEmpty()) parts += "${notYet.joinToString("、")}还没到时候，不算漏餐"
        return DietDimension(ID_REGULARITY, "规律进餐", status, parts.joinToString("，") + "。", "三餐规律，定时定量")
    }

    /**
     * [logMayBePartial]：回看过去的日子时，记到的水很少多半是没记全。这时不判「需补」，
     * 否则记了一杯的日子比一杯没记的日子评价更差。
     */
    private fun water(waterMl: Int, isToday: Boolean, logMayBePartial: Boolean): DietDimension {
        val sparse = waterMl in 1 until WATER_LOW_ML
        val status = when {
            waterMl <= 0 -> DietStatus.INFO
            waterMl >= WATER_TARGET_ML -> DietStatus.GOOD
            !sparse || logMayBePartial -> DietStatus.INFO
            else -> DietStatus.WARN
        }
        val detail = when {
            sparse && logMayBePartial -> "这天只记了约 $waterMl ml 饮水，可能没记全。"
            waterMl > 0 -> "${if (isToday) "今天" else "这天"}饮水约 $waterMl ml。"
            isToday -> "今天还没有饮水记录。"
            else -> "这天没有饮水记录。"
        }
        return DietDimension(ID_WATER, "饮水", status, detail, "每天饮水约 1500–1700ml")
    }
}
