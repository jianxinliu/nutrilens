package com.nutrilens.engine

/**
 * 通用标签/添加剂/污染物 + 乳制品 + 婴幼儿食品。
 * 年份与限值尽量按公开目录填写；不确定处写进 pending，勿当权威结论。
 */
internal val FOOD_STANDARDS_GENERAL: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 7718", year = "2025",
        title = "食品安全国家标准 预包装食品标签通则", category = "通用", kind = "强制性国家标准",
        scope = "预包装食品标签的基本要求、强制标示内容与方式。",
        keyPoints = listOf(
            "必须标示名称、配料表、净含量、生产者信息、日期、贮存条件、食品生产许可证号等",
            "配料按加入量递减顺序排列",
            "过敏原宜醒目标示（修订稿拟强制，现行为推荐）"
        ),
        howToPick = "先看生产日期与保质期，再看配料是否含自己忌口的原料；执行标准号决定产品按什么要求生产。",
        related = listOf("GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "2011 版修订工作进行中，过敏原强制标示以最终发布文本为准"
    ),
    FoodStandard(
        code = "GB 28050", year = "2025",
        title = "食品安全国家标准 预包装食品营养标签通则", category = "通用", kind = "强制性国家标准",
        scope = "预包装食品营养标签的强制标示内容、格式与营养声称条件。",
        keyPoints = listOf(
            "强制标示能量、蛋白质、脂肪、碳水化合物、钠及对应 NRV%",
            "营养声称（如「低钠」「高蛋白」）须满足规定门槛",
            "NRV 见附录 A，用于换算营养素参考值百分比"
        ),
        howToPick = "看钠/糖/饱和脂肪是否偏高，比只看热量更有用；「0 蔗糖」不等于低糖。",
        related = listOf("GB 7718"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2760", year = "2024",
        title = "食品安全国家标准 食品添加剂使用标准", category = "通用", kind = "强制性国家标准",
        scope = "食品添加剂的允许品种、使用范围与最大使用量（或残留量）。",
        keyPoints = listOf(
            "添加剂应按「带入原则」等规则使用，不得超范围超量",
            "附录中按食品分类给出允许使用的添加剂清单",
            "防腐剂、着色剂、甜味剂等是常见关注点"
        ),
        howToPick = "配料里有添加剂不一定有害；对照品类是否允许、有没有替代工艺更重要。",
        related = listOf("GB 14880"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2761", year = "2017",
        title = "食品安全国家标准 食品中真菌毒素限量", category = "通用", kind = "强制性国家标准",
        scope = "食品中黄曲霉毒素、脱氧雪腐镰刀菌烯醇等真菌毒素的限量。",
        keyPoints = listOf(
            "对不同食品类别分别规定真菌毒素限量",
            "粮油、坚果、乳制品等是常见关注品类"
        ),
        howToPick = "选正规渠道、注意发霉异味；坚果/花生油等尤其留意保存条件。",
        related = listOf("GB 2762", "GB 2763"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2762", year = "2025",
        title = "食品安全国家标准 食品中污染物限量", category = "通用", kind = "强制性国家标准",
        scope = "食品中铅、镉、汞、砷等污染物的限量要求。",
        keyPoints = listOf(
            "重金属等污染物按食品类别设定限量",
            "水产品、谷物、蔬菜等限量不同"
        ),
        howToPick = "正规品牌与批次检验更可靠；野生水产/个别产地需更关注镉、汞等。",
        related = listOf("GB 2761", "GB 2763"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2763", year = "2026",
        title = "食品安全国家标准 食品中农药最大残留限量", category = "通用", kind = "强制性国家标准",
        scope = "食品中农药最大残留限量（MRL）。",
        keyPoints = listOf(
            "按农药品种与食品类别设定残留限量",
            "覆盖蔬菜水果谷物等主要农产品"
        ),
        howToPick = "清洗去皮可降低部分残留；不必因「有农药」就全盘否定，关键看是否超标。",
        related = listOf("GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "标准持续增补修订，具体限值以最新发布文本为准"
    ),
    FoodStandard(
        code = "GB 14880", year = "2012",
        title = "食品安全国家标准 食品营养强化剂使用标准", category = "通用", kind = "强制性国家标准",
        scope = "允许用于食品营养强化的物质、使用范围与使用量。",
        keyPoints = listOf(
            "强化剂名单与可强化食品类别有明确限制",
            "超量强化同样不合规"
        ),
        howToPick = "「添加维生素」不等于越好；看强化量是否合理、是否符合自身需求。",
        related = listOf("GB 2760", "GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 29921", year = "2021",
        title = "食品安全国家标准 预包装食品中致病菌限量", category = "通用", kind = "强制性国家标准",
        scope = "预包装食品中沙门氏菌、金黄色葡萄球菌等致病菌限量。",
        keyPoints = listOf(
            "按食品类别规定致病菌限量或不得检出",
            "即食食品要求通常更严"
        ),
        howToPick = "冷藏即食食品注意冷链与开封后尽快食用。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 25190", year = "2010",
        title = "食品安全国家标准 灭菌乳", category = "乳制品", kind = "强制性国家标准",
        scope = "以生牛（羊）乳为原料、经超高温等灭菌制成的液体乳。",
        keyPoints = listOf(
            "蛋白质 ≥2.9 g/100g（牛乳）",
            "非脂乳固体等指标有下限",
            "与巴氏杀菌乳、调制乳区分"
        ),
        grades = "常温灭菌乳",
        howToPick = "配料只有「生牛乳」的灭菌乳更接近原奶；写「复原乳」或加糖/香精的通常是调制乳，执行标准不同。",
        related = listOf("GB 19645", "GB 25191", "GB 19301"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19645", year = "2010",
        title = "食品安全国家标准 巴氏杀菌乳", category = "乳制品", kind = "强制性国家标准",
        scope = "经巴氏杀菌的液体乳，需冷藏保存。",
        keyPoints = listOf(
            "蛋白质 ≥2.9 g/100g（牛乳）",
            "需冷藏，保质期较短",
            "加工强度低于灭菌乳，风味更接近鲜奶"
        ),
        howToPick = "看贮存条件是否「冷藏」；常温货架上的一般不是巴氏杀菌乳。",
        related = listOf("GB 25190", "GB 25191"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 25191", year = "2010",
        title = "食品安全国家标准 调制乳", category = "乳制品", kind = "强制性国家标准",
        scope = "以不低于 80% 的生乳或复原乳为主要原料，添加其他原料制成的液体乳。",
        keyPoints = listOf(
            "乳含量有下限要求",
            "可添加糖、果汁、风味物质等",
            "蛋白质等指标通常低于纯牛奶"
        ),
        howToPick = "想喝「纯牛奶」选灭菌乳/巴氏杀菌乳；调制乳口味丰富但乳含量和营养结构不同。",
        related = listOf("GB 25190", "GB 19645"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19302", year = "2025",
        title = "食品安全国家标准 发酵乳", category = "乳制品", kind = "强制性国家标准",
        scope = "以生乳或乳粉为原料，经特征菌发酵制成的产品。",
        keyPoints = listOf(
            "酸乳、风味发酵乳等分类不同",
            "蛋白质有下限",
            "活菌型需关注贮存温度与活菌数声称"
        ),
        howToPick = "「风味发酵乳」可加糖和果酱，糖往往更高；要控糖优先选原味酸乳并看营养成分表。",
        related = listOf("GB 25190", "GB 19644"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19644", year = "2024",
        title = "食品安全国家标准 乳粉", category = "乳制品", kind = "强制性国家标准",
        scope = "以生乳为原料，经加工制成的粉状产品。",
        keyPoints = listOf(
            "全脂/脱脂/调制乳粉等要求不同",
            "蛋白质、脂肪、水分等有指标",
            "不等于婴幼儿配方乳粉"
        ),
        howToPick = "成人乳粉与婴配粉执行标准完全不同，不要混用。",
        related = listOf("GB 10765", "GB 10767"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19301", year = "2010",
        title = "食品安全国家标准 生乳", category = "乳制品", kind = "强制性国家标准",
        scope = "从健康奶畜乳房挤出的、未经改变成分的常乳，用于加工。",
        keyPoints = listOf(
            "规定酸度、蛋白质、杂质度、微生物等收购",
            "面向原料收购，不是直接饮用产品标准"
        ),
        howToPick = "消费端一般看不到「执行 GB 19301」的成品；成品看灭菌乳/巴氏杀菌乳等标准。",
        related = listOf("GB 25190", "GB 19645"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 10765", year = "2021",
        title = "食品安全国家标准 婴儿配方食品", category = "婴幼儿食品", kind = "强制性国家标准",
        scope = "0–6 月龄婴儿配方食品的技术要求。",
        keyPoints = listOf(
            "能量、蛋白质、脂肪、碳水及多种微量营养素有严格上下限",
            "原料与污染物限量要求严于普通食品"
        ),
        howToPick = "按月龄选段；看是否通过注册、是否在国家市场监管总局配方注册名单。",
        related = listOf("GB 10767", "GB 10769"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 10767", year = "2021",
        title = "食品安全国家标准 较大婴儿和幼儿配方食品", category = "婴幼儿食品", kind = "强制性国家标准",
        scope = "较大婴儿（6–12 月）与幼儿（12–36 月）配方食品。",
        keyPoints = listOf(
            "分段营养素要求不同",
            "不能替代 0–6 月婴儿配方用于小月龄"
        ),
        howToPick = "6 月龄前不要用较大婴儿配方替代一段；转段遵医嘱或按说明。",
        related = listOf("GB 10765"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 10769", year = "2025",
        title = "食品安全国家标准 婴幼儿谷类辅助食品", category = "婴幼儿食品", kind = "强制性国家标准",
        scope = "婴幼儿谷类辅助食品（如米粉）。",
        keyPoints = listOf(
            "对铁等强化与污染物有要求",
            "按月龄与是否添加果蔬肉类等分类"
        ),
        howToPick = "辅食添加按月龄循序渐进；看钠含量，避免过咸。",
        related = listOf("GB 10765", "GB 10770"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    ),
    FoodStandard(
        code = "GB 10770", year = "2025",
        title = "食品安全国家标准 婴幼儿罐装辅助食品", category = "婴幼儿食品", kind = "强制性国家标准",
        scope = "婴幼儿罐装辅助食品。",
        keyPoints = listOf(
            "对原料、污染物与营养成分有规定",
            "按泥糊状等形态分类"
        ),
        howToPick = "开罐后及时冷藏并尽快食用；看配料是否加糖盐。",
        related = listOf("GB 10769"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    )
)
