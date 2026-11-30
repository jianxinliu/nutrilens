package com.nutrilens.engine

/**
 * 常见「药物—食物」相互影响的本地提示。
 *
 * 边界：只提示「你在吃这个药，这类食物需要留意」，并让用户去问医生/药师；
 * 不判断能不能吃、不给剂量、不建议停药。命中依据是记忆里出现过的药名与眼前食物的名称/配料。
 * 依据为常见用药指导与药品说明书中的已知相互作用，不针对任何个体。
 */
data class DrugFoodRule(
    val id: String,
    val drug: String,
    /** 记忆里可能出现的药名、商品名或类别词。 */
    val aliases: List<String>,
    /** 食物名称/配料里的关键词。 */
    val triggers: List<String>,
    val title: String,
    val advice: String
)

data class DrugFoodAlert(
    val ruleId: String,
    val drug: String,
    val trigger: String,
    val title: String,
    val detail: String
)

object DrugFoodRules {

    const val SOURCE = "常见用药指导与药品说明书中的已知食物相互作用"

    val rules: List<DrugFoodRule> = listOf(
        DrugFoodRule(
            id = "warfarin_vitk",
            drug = "华法林",
            aliases = listOf("华法林", "warfarin", "抗凝药"),
            triggers = listOf("菠菜", "西兰花", "羽衣甘蓝", "油菜", "生菜", "韭菜", "香菜", "抹茶", "绿茶"),
            title = "维生素 K 会让华法林效果波动",
            advice = "重点是每天吃得稳定，不要这周猛吃绿叶菜、下周完全不吃。用量与复查按医生安排。"
        ),
        DrugFoodRule(
            id = "statin_grapefruit",
            drug = "他汀类降脂药",
            aliases = listOf("他汀", "阿托伐他汀", "瑞舒伐他汀", "辛伐他汀", "洛伐他汀", "statin"),
            triggers = listOf("葡萄柚", "西柚", "柚子", "柚子茶"),
            title = "葡萄柚可能升高他汀血药浓度",
            advice = "服药期间尽量避开葡萄柚与柚子制品；是否完全不能吃、换哪种水果，请与医生或药师确认。"
        ),
        DrugFoodRule(
            id = "levothyroxine_absorption",
            drug = "左甲状腺素",
            aliases = listOf("左甲状腺素", "优甲乐", "雷替斯", "levothyroxine"),
            triggers = listOf("牛奶", "豆浆", "钙", "铁", "咖啡", "浓茶", "豆制品"),
            title = "钙、铁与咖啡会影响吸收",
            advice = "这类食物与药物错开 4 小时以上；具体间隔与服用时间以医生交代为准。"
        ),
        DrugFoodRule(
            id = "maoi_tyramine",
            drug = "MAOI 类抗抑郁药",
            aliases = listOf("吗氯贝胺", "苯乙肼", "异卡波肼", "反苯环丙胺", "MAOI"),
            triggers = listOf("奶酪", "芝士", "腌肉", "腊肉", "香肠", "火腿", "味噌", "豆豉", "腐乳"),
            title = "酪胺可能让血压升高",
            advice = "发酵与腌制的食物酪胺较高，服药期间需要留意；是否完全忌口请遵医嘱。"
        ),
        DrugFoodRule(
            id = "metformin_alcohol",
            drug = "二甲双胍",
            aliases = listOf("二甲双胍", "metformin"),
            triggers = listOf("酒", "白酒", "啤酒", "红酒", "黄酒", "料酒"),
            title = "饮酒增加乳酸酸中毒风险",
            advice = "空腹大量饮酒风险更高；具体能不能喝、喝多少，请先问医生。"
        ),
        DrugFoodRule(
            id = "cephalosporin_alcohol",
            drug = "头孢类/甲硝唑",
            aliases = listOf("头孢", "甲硝唑", "替硝唑", "奥硝唑"),
            triggers = listOf("酒", "白酒", "啤酒", "红酒", "黄酒", "料酒", "酒酿"),
            title = "用药期间应避免饮酒",
            advice = "包括含酒精的饮料与酒酿；停药后也需要间隔一段时间，具体以说明书和医嘱为准。"
        ),
        DrugFoodRule(
            id = "acei_potassium",
            drug = "ACEI/ARB 类降压药",
            aliases = listOf("卡托普利", "依那普利", "贝那普利", "氯沙坦", "缬沙坦", "厄贝沙坦", "沙坦", "普利"),
            triggers = listOf("低钠盐", "代盐", "钾盐", "钾补充剂", "香蕉"),
            title = "血钾可能升高",
            advice = "低钠盐与代盐往往含钾，是否能用请先问医生；肾功能不全者尤其需要留意。"
        ),
        DrugFoodRule(
            id = "iron_absorption",
            drug = "铁剂",
            aliases = listOf("硫酸亚铁", "富马酸亚铁", "琥珀酸亚铁", "补铁", "铁剂"),
            triggers = listOf("茶", "咖啡", "牛奶", "钙片", "咖啡因"),
            title = "茶、咖啡与钙会减少铁吸收",
            advice = "与这类饮品错开 1–2 小时；配合维生素 C 更有利于吸收，具体方案遵医嘱。"
        ),
        DrugFoodRule(
            id = "digoxin_liquorice",
            drug = "地高辛",
            aliases = listOf("地高辛", "digoxin"),
            triggers = listOf("甘草", "甘草片", "甘草茶", "话梅"),
            title = "甘草可能加重低钾与心律风险",
            advice = "含甘草的零食与冲剂需要留意；服用期间出现不适及时就医。"
        ),
        DrugFoodRule(
            id = "allopurinol_alcohol",
            drug = "别嘌醇/非布司他",
            aliases = listOf("别嘌醇", "非布司他", "降尿酸"),
            triggers = listOf("酒", "白酒", "啤酒", "动物内脏", "猪肝", "海鲜", "沙丁鱼", "浓肉汤"),
            title = "酒精与高嘌呤食物会推高尿酸",
            advice = "痛风急性期尤其需要避开；用药与饮食怎么配合，请按医生方案。"
        )
    )

    /** 记忆里提到过哪些药（按规则去重）。 */
    fun drugsMentioned(memoryText: String): List<DrugFoodRule> {
        val text = memoryText.lowercase()
        if (text.isBlank()) return emptyList()
        return rules.filter { r -> r.aliases.any { text.contains(it.lowercase()) } }
    }

    /**
     * 记忆里提到的药 × 眼前食物的名称与配料。
     * [foodText] 建议传「名称 + 配料原文」，命中更准。
     */
    fun alerts(memoryText: String, foodText: String): List<DrugFoodAlert> {
        val drugs = drugsMentioned(memoryText)
        if (drugs.isEmpty() || foodText.isBlank()) return emptyList()
        val food = foodText.lowercase()
        return drugs.flatMap { rule ->
            val hit = rule.triggers.firstOrNull { food.contains(it.lowercase()) }
            if (hit == null) emptyList()
            else listOf(
                DrugFoodAlert(
                    ruleId = rule.id,
                    drug = rule.drug,
                    trigger = hit,
                    title = rule.title,
                    detail = "你在服用${rule.drug}，这条里含「$hit」。${rule.advice}（$SOURCE）"
                )
            )
        }.distinctBy { it.ruleId }
    }
}
