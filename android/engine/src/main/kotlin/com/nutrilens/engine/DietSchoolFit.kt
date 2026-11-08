package com.nutrilens.engine

/**
 * 用户所选饮食流派 vs 当日已记录食物的本地对照。
 *
 * 只做可解释的结构提醒（有/无、偏多偏少），不估热量、不诊断、不宣称「达标即健康」。
 * 食材可本土化替换：如地中海的橄榄油可用菜籽油/茶油理解，关键看模式而非品牌进口货。
 */
data class DietSchoolGap(
    val id: String,
    val title: String,
    val status: DietStatus,
    val detail: String,
    val advice: String
)

data class DietSchoolDayReport(
    val schoolId: String,
    val schoolTitle: String,
    val gaps: List<DietSchoolGap>,
    val notes: List<String> = emptyList()
) {
    val warnCount: Int get() = gaps.count { it.status == DietStatus.WARN }
    val summary: String
        get() {
            val warn = gaps.firstOrNull { it.status == DietStatus.WARN }
            if (warn != null) return "相对「$schoolTitle」：${warn.detail}"
            val info = gaps.firstOrNull { it.status == DietStatus.INFO }
            if (info != null) return "相对「$schoolTitle」：${info.detail}"
            return "相对「$schoolTitle」：今天记录与该模式大体贴近，继续保持。"
        }
}

object DietSchoolFit {

    const val DEFAULT_SCHOOL_ID = "mediterranean"

    /**
     * 可作为「日常饮食模式」选择的条目。
     *
     * 知识库里还有孕期膳食要点、减重药/GLP-1 用药期间饮食注意、弹性素食怎么吃够营养这类说明条目，
     * 它们是特定人群/特定情境的补充内容，不该被当成长期日常模式来对照，因此不进入选择列表。
     */
    private val SELECTABLE_IDS = listOf(
        "mediterranean",
        "dash",
        "low_carb",
        "keto",
        "intermittent_fasting",
        "vegetarian_flexitarian",
        "high_protein",
        "anti_inflammatory",
        "mind",
        "nordic",
        "low_fodmap"
    )

    /** 有专属对照规则的流派；其余 id 走中性通用对照。 */
    private val RULE_IDS = SELECTABLE_IDS.toSet()

    /** 全部可选饮食流派（知识库 DIET_SCHOOL 中可作日常模式的部分）。 */
    fun schools(): List<AdvisorKnowledgeEntry> =
        AdvisorKnowledgeLibrary.byKind(AdvisorTopicKind.DIET_SCHOOL).filter { it.id in SELECTABLE_IDS }

    /** 解析任意 DIET_SCHOOL 条目（含不可选的说明条目），用于展示介绍内容。 */
    fun schoolOrDefault(id: String?): AdvisorKnowledgeEntry {
        val raw = id?.trim().orEmpty()
        return AdvisorKnowledgeLibrary.byId(raw)?.takeIf { it.kind == AdvisorTopicKind.DIET_SCHOOL }
            ?: AdvisorKnowledgeLibrary.byId(DEFAULT_SCHOOL_ID)
            ?: schools().first()
    }

    /** 把持久化的 id 归一为可选模式；不在白名单内的一律回落默认。 */
    fun resolveId(id: String?): String {
        val raw = id?.trim().orEmpty()
        return if (raw in SELECTABLE_IDS) raw else DEFAULT_SCHOOL_ID
    }

    /**
     * 对照当日餐食。无餐食时只给 INFO，避免空数据吓用户。
     */
    fun analyzeDay(
        schoolId: String?,
        meals: List<DietMeal>,
        waterMl: Int = 0
    ): DietSchoolDayReport = analyzeDayFor(schoolOrDefault(schoolId), meals, waterMl)

    /**
     * 对照指定的知识条目。抽成独立入口，便于单测覆盖「知识库新增条目但还没写专属规则」的兜底路径。
     */
    internal fun analyzeDayFor(
        school: AdvisorKnowledgeEntry,
        meals: List<DietMeal>,
        waterMl: Int = 0
    ): DietSchoolDayReport {
        val foods = meals.flatMap { it.foods }
        if (foods.isEmpty()) {
            return DietSchoolDayReport(
                schoolId = school.id,
                schoolTitle = school.title,
                gaps = listOf(
                    DietSchoolGap(
                        id = "empty",
                        title = "先记一餐",
                        status = DietStatus.INFO,
                        detail = "今天还没有食物记录，记一餐后才能看是否贴近「${school.title}」。",
                        advice = "拍照或描述一餐即可；对照只看结构，不要求买齐进口食材。"
                    )
                ),
                notes = listOf(localizationNote(school.id))
            )
        }

        val tagSets = foods.map { f ->
            FoodTagger.tags(f.name, f.category) + f.tagHints
        }
        val facts = TagFacts(tagSets)
        val gaps = when (school.id) {
            "mediterranean" -> mediterranean(facts)
            "dash" -> dash(facts)
            "low_carb" -> lowCarb(facts)
            "keto" -> keto(facts)
            "intermittent_fasting" -> intermittentFasting(meals)
            "vegetarian_flexitarian", "flexitarian_detail" -> flexitarian(facts)
            "high_protein" -> highProtein(facts, meals)
            "anti_inflammatory" -> antiInflammatory(facts)
            "mind" -> mind(facts)
            "nordic" -> nordic(facts)
            "low_fodmap" -> lowFodmap()
            "pregnancy_diet" -> pregnancy(facts)
            "glp1_diet_notes" -> glp1(facts)
            // 没有专属规则时给中性提示，不借用其他流派的判断标准
            else -> generic(facts)
        }

        val withWater = gaps + waterHint(waterMl)
        return DietSchoolDayReport(
            schoolId = school.id,
            schoolTitle = school.title,
            gaps = withWater.filter { it.status != DietStatus.GOOD },
            notes = listOfNotNull(
                localizationNote(school.id),
                "该模式暂无专属对照规则，仅按通用膳食结构提示。".takeIf { school.id !in RULE_IDS },
                school.howToPractice.firstOrNull()?.let { "模式提示：$it" }
            )
        )
    }

    /** 介绍页可展示的本土化说明。 */
    fun localizationNote(schoolId: String): String = when (schoolId) {
        "mediterranean", "mind", "anti_inflammatory" ->
            "本土化：橄榄油可用菜籽油、茶油等常见植物油替代；鱼类用国内常见海鱼/河鱼即可，不必强求进口三文鱼。"
        "nordic" ->
            "本土化：北欧的菜籽油、燕麦、浆果可用国内菜籽油、燕麦片、当季浆果/猕猴桃等替换，看模式不看产地标签。"
        "dash" ->
            "本土化：控盐优先——少腌菜酱汁；钾来自国内常见蔬果即可，有肾病等限制时遵医嘱。"
        "vegetarian_flexitarian", "flexitarian_detail" ->
            "本土化：豆腐、豆浆、蛋奶、毛豆都是顺手的植物蛋白，不必改成西式沙拉才能叫弹性素。"
        "low_carb", "keto" ->
            "本土化：主食可换成杂粮少量或蔬菜垫饱；用油用国内常见烹饪油即可，重点是少糖少精制粉。"
        else ->
            "建议用你常吃、好买的食物做等价替换，而不是照搬外文食谱里的小众食材。"
    }

    // ── 各流派规则（确定性、可单测）──────────────────────

    private fun mediterranean(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "veg",
            title = "蔬菜",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG),
            detailMiss = "还没看到蔬菜。",
            advice = "加一份绿叶菜或时令蔬菜；炒菜油可用菜籽油/茶油代替橄榄油。"
        ),
        need(
            id = "plant_fat_or_fish",
            title = "鱼/坚果",
            ok = f.any(FoodTag.FISH, FoodTag.NUTS),
            detailMiss = "还没有鱼或坚果。",
            advice = "本周安排鱼虾，或用一小把坚果作加餐；不必追求进口橄榄油品牌。",
            soft = true
        ),
        preferWholeGrain(f),
        limitProcessed(f),
        limitSugarFried(f)
    )

    private fun dash(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "veg_fruit",
            title = "蔬果",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG) && f.any(FoodTag.FRUIT),
            detailMiss = "蔬果还不够齐（最好蔬菜+水果都有）。",
            advice = "正餐加蔬菜，再加一份水果；控盐比堆进口食材更重要。"
        ),
        need(
            id = "dairy",
            title = "奶类",
            ok = f.any(FoodTag.DAIRY),
            detailMiss = "还没看到奶或酸奶。",
            advice = "一杯奶或无糖酸奶即可；乳糖不耐受可用低乳糖/豆浆等替换并留意钙。",
            soft = true
        ),
        warnIf(
            id = "salt",
            title = "腌制偏咸",
            hit = f.any(FoodTag.PICKLED_SALTED),
            detail = "出现了腌制/咸香加工食品。",
            advice = "DASH 更强调少钠：酱汁少蘸、腌菜换新鲜蔬菜。"
        ),
        preferWholeGrain(f),
        limitProcessed(f),
        limitSugarFried(f)
    )

    private fun lowCarb(f: TagFacts): List<DietSchoolGap> = listOf(
        warnIf(
            id = "refined",
            title = "精制主食偏多",
            hit = f.count(FoodTag.REFINED_GRAIN) >= 2 && !f.any(FoodTag.WHOLE_GRAIN),
            detail = "精制主食较多、全谷很少。",
            advice = "控碳日把白米饭/面条减半，用蔬菜和蛋白垫饱。"
        ),
        need(
            id = "protein_veg",
            title = "蛋白+蔬菜",
            ok = f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY) &&
                f.any(FoodTag.VEG, FoodTag.DARK_VEG),
            detailMiss = "蛋白或蔬菜还不足。",
            advice = "一餐至少有一份肉蛋鱼豆 + 一份蔬菜。"
        ),
        limitSugarFried(f)
    )

    private fun keto(f: TagFacts): List<DietSchoolGap> = listOf(
        DietSchoolGap(
            id = "keto_scope",
            title = "生酮提醒",
            status = DietStatus.INFO,
            detail = "App 无法从照片判断是否进入酮症，只提醒少糖少淀粉结构。",
            advice = "医嘱或特殊需求外，长期生酮需专业评估；日常可用控碳思路替代极端限制。"
        ),
        warnIf(
            id = "carby",
            title = "淀粉/糖",
            hit = f.any(FoodTag.REFINED_GRAIN, FoodTag.POTATO, FoodTag.SUGARY_DRINK, FoodTag.DESSERT),
            detail = "记录里仍有精制主食、薯类、含糖饮料或甜点。",
            advice = "若坚持生酮取向，先去掉含糖饮料与甜点，主食显著减少。"
        ),
        need(
            id = "protein",
            title = "蛋白",
            ok = f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY),
            detailMiss = "还没看到明确蛋白来源。",
            advice = "每餐保留蛋/鱼禽肉/豆腐等。"
        )
    )

    private fun intermittentFasting(meals: List<DietMeal>): List<DietSchoolGap> {
        val times = meals.map { it.eatenAt }.sorted()
        if (times.size < 2) {
            return listOf(
                DietSchoolGap(
                    id = "if_data",
                    title = "进食窗口",
                    status = DietStatus.INFO,
                    detail = "记录餐次还少，暂时看不清进食时间跨度。",
                    advice = "轻断食看的是进食窗口；把三餐时间记全更有用。"
                )
            )
        }
        val spanH = (times.last() - times.first()) / 3_600_000.0
        val late = meals.any { hourOf(it.eatenAt) >= 22 || hourOf(it.eatenAt) < 5 }
        return listOfNotNull(
            if (spanH > 12) DietSchoolGap(
                id = "window",
                title = "进食窗口偏长",
                status = DietStatus.WARN,
                detail = "今天从第一口到最后一口大约 ${spanH.toInt()} 小时。",
                advice = "常见 16:8 把进食收在约 8 小时内；可先把夜宵提前或去掉。"
            ) else DietSchoolGap(
                id = "window_ok",
                title = "进食窗口",
                status = DietStatus.GOOD,
                detail = "进食跨度大约 ${spanH.toInt()} 小时。",
                advice = ""
            ),
            if (late) DietSchoolGap(
                id = "late",
                title = "过晚进食",
                status = DietStatus.INFO,
                detail = "有深夜或凌晨进食记录。",
                advice = "若在练轻断食，尽量把末餐提前到睡前 2–3 小时。"
            ) else null
        )
    }

    private fun flexitarian(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "plant_protein",
            title = "植物蛋白",
            ok = f.any(FoodTag.SOY, FoodTag.EGG, FoodTag.DAIRY, FoodTag.NUTS) ||
                f.count(FoodTag.FISH, FoodTag.POULTRY) >= 1,
            detailMiss = "植物蛋白（或蛋奶鱼禽）还不明显。",
            advice = "少肉日用豆腐/豆浆/蛋奶顶上；有肉的日子也可以「肉减半、豆加倍」。"
        ),
        need(
            id = "veg",
            title = "蔬菜",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG),
            detailMiss = "蔬菜还不足。",
            advice = "植物为主不等于只吃白米饭，请加上蔬菜。"
        ),
        warnIf(
            id = "processed",
            title = "加工肉",
            hit = f.any(FoodTag.PROCESSED_MEAT),
            detail = "出现了加工肉制品。",
            advice = "弹性素食也建议少香肠火腿，换成新鲜禽鱼或豆制品。"
        )
    )

    private fun highProtein(f: TagFacts, meals: List<DietMeal>): List<DietSchoolGap> {
        val proteinTags = arrayOf(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY)
        val mainMeals = meals.filter { it.mealType in listOf("早餐", "午餐", "晚餐") }
        val weakMains = mainMeals.count { meal ->
            meal.foods.none { food ->
                val tags = FoodTagger.tags(food.name, food.category) + food.tagHints
                proteinTags.any { it in tags }
            }
        }
        return listOf(
            need(
                id = "protein_day",
                title = "全天蛋白",
                ok = f.any(*proteinTags),
                detailMiss = "今天还没看到明确蛋白来源。",
                advice = "每餐安排蛋/肉鱼虾/豆腐奶等。"
            ),
            if (mainMeals.isNotEmpty() && weakMains > 0) DietSchoolGap(
                id = "protein_meals",
                title = "有的正餐缺蛋白",
                status = DietStatus.WARN,
                detail = "有 $weakMains 顿正餐几乎看不到蛋白。",
                advice = "增肌或高蛋白取向时，正餐都留一份蛋白更稳。"
            ) else DietSchoolGap(
                id = "protein_meals_ok",
                title = "正餐蛋白",
                status = DietStatus.GOOD,
                detail = "正餐蛋白分布还可以。",
                advice = ""
            )
        )
    }

    private fun antiInflammatory(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "plants",
            title = "植物性食物",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG, FoodTag.FRUIT, FoodTag.WHOLE_GRAIN, FoodTag.NUTS),
            detailMiss = "蔬果全谷坚果还偏少。",
            advice = "多一点深色蔬菜、水果或一小把坚果；烹调油可用菜籽油/茶油。"
        ),
        limitProcessed(f),
        limitSugarFried(f)
    )

    private fun mind(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "leafy",
            title = "绿叶菜",
            ok = f.any(FoodTag.DARK_VEG),
            detailMiss = "还没看到深色/绿叶菜。",
            advice = "MIND 很看重绿叶菜：菠菜、青菜、西兰花都行。"
        ),
        need(
            id = "berry_nut_fish",
            title = "浆果/坚果/鱼",
            ok = f.any(FoodTag.FRUIT, FoodTag.NUTS, FoodTag.FISH),
            detailMiss = "浆果、坚果或鱼还没出现。",
            advice = "用当季水果/浆果、坚果或鱼虾点一下即可，不必全进口。",
            soft = true
        ),
        limitProcessed(f),
        limitSugarFried(f)
    )

    private fun nordic(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "whole_or_root",
            title = "全谷/根茎",
            ok = f.any(FoodTag.WHOLE_GRAIN, FoodTag.POTATO),
            detailMiss = "全谷或薯类根茎还不足。",
            advice = "燕麦、糙米、土豆/红薯都符合北欧骨架；油可用菜籽油。",
            soft = true
        ),
        need(
            id = "fish_or_veg",
            title = "鱼或蔬菜",
            ok = f.any(FoodTag.FISH) || f.any(FoodTag.VEG, FoodTag.DARK_VEG),
            detailMiss = "鱼和蔬菜都偏少。",
            advice = "优先鱼虾 + 时令蔬菜。"
        ),
        limitProcessed(f),
        limitSugarFried(f)
    )

    private fun lowFodmap(): List<DietSchoolGap> = listOf(
        DietSchoolGap(
            id = "fodmap_scope",
            title = "低 FODMAP 边界",
            status = DietStatus.INFO,
            detail = "低 FODMAP 是阶段性医疗营养工具，App 不会根据菜名自动判你「违规」。",
            advice = "若在专业指导下执行，请按营养师清单记录耐受；缓解后应扩大食物多样性。"
        )
    )

    /**
     * 没有专属规则时的中性对照：只讲通用膳食结构，且全部用 INFO，不冒充该流派的判断标准。
     */
    private fun generic(f: TagFacts): List<DietSchoolGap> = listOf(
        DietSchoolGap(
            id = "generic_scope",
            title = "通用对照",
            status = DietStatus.INFO,
            detail = "该模式暂无专属对照规则，下面只按通用膳食结构给提示。",
            advice = "可在「模式说明」里看它的原则，再自行对照。"
        ),
        need(
            id = "generic_veg",
            title = "蔬菜",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG),
            detailMiss = "还没看到蔬菜。",
            advice = "每餐尽量留一份蔬菜。",
            soft = true
        ),
        need(
            id = "generic_protein",
            title = "蛋白",
            ok = f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
            detailMiss = "还没看到明确的蛋白来源。",
            advice = "每餐留一份蛋/肉鱼/豆制品。",
            soft = true
        ),
        limitSugarFried(f)
    )

    private fun pregnancy(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "protein",
            title = "优质蛋白",
            ok = f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
            detailMiss = "优质蛋白还不明显。",
            advice = "肉蛋鱼虾豆奶保证做熟；补剂与检查遵产科医嘱。"
        ),
        need(
            id = "veg_dairy",
            title = "蔬菜与奶",
            ok = f.any(FoodTag.VEG, FoodTag.DARK_VEG) || f.any(FoodTag.DAIRY),
            detailMiss = "深色蔬菜或奶类还可以再补。",
            advice = "每天争取深色蔬菜 + 奶或酸奶。",
            soft = true
        ),
        warnIf(
            id = "alcohol_sugar_fried",
            title = "油炸/含糖",
            hit = f.any(FoodTag.FRIED, FoodTag.SUGARY_DRINK),
            detail = "出现了油炸或含糖饮料。",
            advice = "孕期更建议少油炸、少含糖饮料，酒精应避免。"
        )
    )

    private fun glp1(f: TagFacts): List<DietSchoolGap> = listOf(
        need(
            id = "protein",
            title = "蛋白优先",
            ok = f.any(FoodTag.EGG, FoodTag.FISH, FoodTag.POULTRY, FoodTag.RED_MEAT, FoodTag.SOY, FoodTag.DAIRY),
            detailMiss = "食欲下降时更容易吃得过素，今天蛋白偏少。",
            advice = "小份也要先吃到蛋白；用药方案只听处方医生。"
        ),
        warnIf(
            id = "heavy",
            title = "油腻重口",
            hit = f.any(FoodTag.FRIED, FoodTag.PROCESSED_MEAT),
            detail = "油炸或加工肉可能加重胃肠不适。",
            advice = "用药期间更宜清蒸炖煮、少一次吃太撑。"
        )
    )

    // ── 共用片段 ─────────────────────────────────────────

    private fun preferWholeGrain(f: TagFacts): DietSchoolGap =
        if (f.any(FoodTag.REFINED_GRAIN) && !f.any(FoodTag.WHOLE_GRAIN)) DietSchoolGap(
            id = "whole_grain",
            title = "全谷",
            status = DietStatus.INFO,
            detail = "主食偏精制，还没有全谷。",
            advice = "可把一部分白米面换成燕麦、糙米、杂粮；量不必一次改很大。"
        ) else DietSchoolGap(
            id = "whole_grain_ok",
            title = "全谷",
            status = DietStatus.GOOD,
            detail = "全谷情况可接受。",
            advice = ""
        )

    private fun limitProcessed(f: TagFacts): DietSchoolGap =
        warnIf(
            id = "processed_meat",
            title = "加工肉",
            hit = f.any(FoodTag.PROCESSED_MEAT),
            detail = "出现了加工肉制品。",
            advice = "能换成新鲜禽鱼肉或豆制品更好。"
        )

    private fun limitSugarFried(f: TagFacts): DietSchoolGap =
        warnIf(
            id = "sugar_fried",
            title = "糖油炸",
            hit = f.any(FoodTag.SUGARY_DRINK, FoodTag.DESSERT, FoodTag.FRIED),
            detail = "有含糖饮料、甜点或油炸。",
            advice = "本周把油炸/甜饮频次降下来，比纠结单一食材品牌更有效。"
        )

    private fun waterHint(waterMl: Int): DietSchoolGap =
        when {
            waterMl <= 0 -> DietSchoolGap(
                id = "water",
                title = "饮水",
                status = DietStatus.INFO,
                detail = "还没有饮水记录。",
                advice = "记得喝水；拍照识别到水会自动记。"
            )
            waterMl < 800 -> DietSchoolGap(
                id = "water_low",
                title = "饮水",
                status = DietStatus.INFO,
                detail = "已记饮水约 ${waterMl}ml，还可再补一些。",
                advice = "少量多次即可。"
            )
            else -> DietSchoolGap(
                id = "water_ok",
                title = "饮水",
                status = DietStatus.GOOD,
                detail = "饮水记录约 ${waterMl}ml。",
                advice = ""
            )
        }

    private fun need(
        id: String,
        title: String,
        ok: Boolean,
        detailMiss: String,
        advice: String,
        soft: Boolean = false
    ): DietSchoolGap = if (ok) DietSchoolGap(id, title, DietStatus.GOOD, "已覆盖。", "")
    else DietSchoolGap(id, title, if (soft) DietStatus.INFO else DietStatus.WARN, detailMiss, advice)

    private fun warnIf(
        id: String,
        title: String,
        hit: Boolean,
        detail: String,
        advice: String
    ): DietSchoolGap = if (hit) DietSchoolGap(id, title, DietStatus.WARN, detail, advice)
    else DietSchoolGap(id, title, DietStatus.GOOD, "未见明显问题。", "")

    private fun hourOf(epochMs: Long): Int {
        // 用本地默认时区的小时；引擎单测里用固定偏移即可。
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = epochMs
        return cal.get(java.util.Calendar.HOUR_OF_DAY)
    }

    private class TagFacts(private val tagSets: List<Set<FoodTag>>) {
        fun any(vararg tags: FoodTag) = tagSets.any { s -> tags.any { it in s } }
        fun count(vararg tags: FoodTag) = tagSets.count { s -> tags.any { it in s } }
    }
}
