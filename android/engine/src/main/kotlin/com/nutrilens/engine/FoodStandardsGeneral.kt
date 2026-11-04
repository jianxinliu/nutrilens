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
            "强制标示 9 项：名称、配料表、净含量、生产者/经销者名称地址联系方式、生产日期与保质期、贮存条件、食品生产许可证编号、产品标准代号、营养标签（GB 28050）",
            "配料按加入量从多到少排列；加入量≤2% 的配料可不按顺序",
            "日期按「年-月-日」标示，净含量与食品名称同一展示版面"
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
            "强制标示能量、蛋白质、脂肪、碳水化合物、钠及各自 NRV%",
            "「低钠」≤120 mg/100g；「低脂」≤3 g/100g 固体、≤1.5 g/100mL 液体",
            "「高蛋白」≥12 g/100g 固体、≥6 g/100mL 液体；「无糖」≤0.5 g/100g"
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
            "按食品分类规定每种添加剂的最大使用量（g/kg）或残留量，见附录 A 表格",
            "同一功能的添加剂混合使用时，各自用量占其最大使用量的比例之和 ≤1",
            "符合「带入原则」时可由配料带入，但不得在终产品中起工艺作用"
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
            "黄曲霉毒素 B1：花生及其制品 ≤20 μg/kg，大米 ≤10 μg/kg，婴幼儿配方食品 ≤0.5 μg/kg",
            "脱氧雪腐镰刀菌烯醇：小麦、玉米及其制品 ≤1000 μg/kg",
            "展青霉素：苹果汁、山楂制品 ≤50 μg/kg"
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
            "铅：大米 ≤0.2 mg/kg，叶菜 ≤0.3 mg/kg，鱼类 ≤0.5 mg/kg",
            "镉：大米 ≤0.2 mg/kg，叶菜 ≤0.2 mg/kg，甲壳类 ≤0.5 mg/kg",
            "甲基汞：肉食性鱼类 ≤1.0 mg/kg，其他水产 ≤0.5 mg/kg"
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
            "按「农药品种 × 食品类别」逐项规定最大残留限量（MRL），标准正文表格逐条列出",
            "叶菜、水果等鲜食农产品多数 MRL 在 0.1–5 mg/kg 量级，具体数值查对应条目",
            "未列出的农药/食品组合按「不得检出」或参照相关类别处理"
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
            "只允许名单内的营养强化剂用于指定食品类别，并规定使用量（如谷物制品中铁 14–40 mg/kg）",
            "不得超范围、超量强化；同一营养素多种来源合计计算",
            "标签应标示强化量（属于营养成分标示范围时）"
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
            "即食食品沙门氏菌：n=5、c=0、m=0/25 g（不得检出）",
            "金黄色葡萄球菌：n=5、c=1、m=100 CFU/g、M=1000 CFU/g（部分类别）",
            "单核细胞增生李斯特氏菌：n=5、c=0、m=0/25 g（高风险即食食品）"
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
            "蛋白质 ≥2.9 g/100g，非脂乳固体 ≥8.1 g/100g",
            "全脂灭菌乳脂肪 ≥3.1 g/100g；仅以生牛（羊）乳为原料，可复原乳但须标注",
            "商业无菌；酸度 12–18 °T"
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
            "蛋白质 ≥2.9 g/100g，非脂乳固体 ≥8.1 g/100g，脂肪 ≥3.1 g/100g（全脂）",
            "菌落总数 n=5、c=2、m=5×10⁴、M=10⁵ CFU/mL；大肠菌群 n=5、c=2、m=1、M=5 CFU/mL",
            "仅限冷藏销售，须经巴氏杀菌"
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
            "以 ≥80% 的生牛（羊）乳或复原乳为主要原料",
            "蛋白质 ≥2.3 g/100g；脂肪 ≥2.5 g/100g（全脂）",
            "可添加糖、风味物质，但不得添加非乳蛋白替代乳蛋白（以标准正文为准）"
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
            "酸乳蛋白质 ≥2.9 g/100g，风味酸乳 ≥2.3 g/100g",
            "未杀菌型产品乳酸菌数 ≥1×10⁶ CFU/g",
            "仅用嗜热链球菌和保加利亚乳杆菌发酵的才能叫「酸乳」"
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
            "全脂乳粉：蛋白质 ≥非脂乳固体的 34%，脂肪 ≥26 g/100g",
            "调制乳粉：蛋白质 ≥16.5 g/100g",
            "水分 ≤5.0 g/100g；菌落总数 n=5、c=2、m=5×10⁴、M=2×10⁵ CFU/g"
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
            "蛋白质 ≥2.8 g/100g，脂肪 ≥3.1 g/100g，非脂乳固体 ≥8.1 g/100g",
            "菌落总数 ≤2×10⁶ CFU/mL；酸度 12–18 °T",
            "仅用于乳制品加工，不是直接饮用的成品标准"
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
            "蛋白质 0.45–0.70 g/100kJ（以 1 段婴儿配方为例，按标准表执行）",
            "脂肪 1.05–1.40 g/100kJ；碳水化合物 2.2–3.3 g/100kJ",
            "铅 ≤0.15 mg/kg；维生素与矿物质均有上下限，不得随意加减"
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
            "较大婴儿配方蛋白质 0.7–1.2 g/100kJ，幼儿配方 0.7–1.2 g/100kJ（按分段表执行）",
            "脂肪、碳水化合物与微量营养素分段设定上下限",
            "仅适用于 6 月龄以上，不能替代 0–6 月婴儿配方"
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
            "能量 1250–2500 kJ/100g（按品类）；蛋白质有下限要求",
            "铁 0.25–0.50 mg/100kJ（强化要求），钠 ≤24 mg/100kJ",
            "铅 ≤0.2 mg/kg；真菌毒素与污染物限量严于普通食品"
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
