package com.nutrilens.engine

/** 主食、烘焙、零食、速冻与豆制品。 */
internal val FOOD_STANDARDS_STAPLE: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 2715", year = "2016",
        title = "食品安全国家标准 粮食", category = "主食", kind = "强制性国家标准",
        scope = "谷物粮食的卫生要求。",
        keyPoints = listOf(
            "铅 ≤0.2 mg/kg；镉 ≤0.2 mg/kg（稻谷、大米）",
            "黄曲霉毒素 B1 ≤10 μg/kg（大米）；脱氧雪腐镰刀菌烯醇 ≤1000 μg/kg（小麦）",
            "水分按粮种设上限（稻谷 ≤14.5%）"
        ),
        howToPick = "大米面粉等主食优先正规渠道，注意防潮防霉。",
        related = listOf("GB 2761", "GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB/T 1355", year = "",
        title = "小麦粉", category = "主食", kind = "推荐性国家标准",
        scope = "小麦粉的质量要求（等级与加工精度等）。",
        keyPoints = listOf(
            "按加工精度等分等级",
            "灰分、含砂量等有指标",
            "食品安全指标同时适用相关强制标准"
        ),
        howToPick = "家庭常用中筋即可；看是否增白、配料是否只有小麦。",
        related = listOf("GB 2715"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "年份与现行有效版本以国家标准全文公开系统为准"
    ),
    FoodStandard(
        code = "GB/T 1354", year = "",
        title = "大米", category = "主食", kind = "推荐性国家标准",
        scope = "大米的质量等级与规格。",
        keyPoints = listOf(
            "按等级规定加工精度、碎米率等",
            "与食品安全强制标准配合使用"
        ),
        howToPick = "选等级清晰、新鲜无陈米味的即可；产地名不是执行标准。",
        related = listOf("GB 2715"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "年份以公开目录为准"
    ),
    FoodStandard(
        code = "GB 7099", year = "2015",
        title = "食品安全国家标准 糕点、面包", category = "烘焙", kind = "强制性国家标准",
        scope = "糕点与面包的卫生与感官要求。",
        keyPoints = listOf(
            "酸价 ≤5 mg KOH/g，过氧化值 ≤0.25 g/100g（以脂肪计）",
            "菌落总数 n=5、c=2、m=10⁴、M=10⁵ CFU/g；大肠菌群 n=5、c=2、m=10、M=100 CFU/g",
            "霉菌 ≤150 CFU/g（糕点）"
        ),
        howToPick = "看糖油含量；短保冷藏糕点与长保包装糕点风险点不同。",
        related = listOf("GB 2760", "GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 7100", year = "2015",
        title = "食品安全国家标准 饼干", category = "烘焙", kind = "强制性国家标准",
        scope = "饼干的技术要求。",
        keyPoints = listOf(
            "酸价 ≤5 mg KOH/g，过氧化值 ≤0.25 g/100g",
            "水分 ≤6.5 g/100g（酥性/韧性饼干按类）；菌落总数 n=5、c=2、m=10⁴、M=10⁵ CFU/g",
            "不得使用非食用物质；铝残留按 GB 2760 执行"
        ),
        howToPick = "夹心/涂层饼干糖脂更高；看营养成分表比看谷物宣传更实在。",
        related = listOf("GB 7099", "GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 17401", year = "2014",
        title = "食品安全国家标准 膨化食品", category = "零食", kind = "强制性国家标准",
        scope = "膨化食品的技术要求。",
        keyPoints = listOf(
            "水分 ≤7.0 g/100g；酸价 ≤5 mg KOH/g；过氧化值 ≤0.25 g/100g",
            "菌落总数 n=5、c=2、m=10⁴、M=10⁵ CFU/g",
            "膨化食品不得添加铝色淀等着色剂（按 GB 2760 范围）"
        ),
        howToPick = "钠和油往往偏高；当作零食限量吃。",
        related = listOf("GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19300", year = "2014",
        title = "食品安全国家标准 坚果与籽类食品", category = "零食", kind = "强制性国家标准",
        scope = "坚果与籽类食品的技术要求。",
        keyPoints = listOf(
            "酸价 ≤3 mg KOH/g，过氧化值 ≤0.5 g/100g（以脂肪计，坚果籽类）",
            "黄曲霉毒素 B1：花生 ≤5 μg/kg，其他坚果 ≤5 μg/kg",
            "菌落总数 n=5、c=2、m=10⁴、M=10⁵ CFU/g（烘炒类）"
        ),
        howToPick = "闻是否哈喇味；霉变坚果不要吃。",
        related = listOf("GB 2761", "GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 7098", year = "2025",
        title = "食品安全国家标准 罐头食品", category = "罐头", kind = "强制性国家标准",
        scope = "罐头食品的技术要求。",
        keyPoints = listOf(
            "商业无菌（低酸罐头）或按酸度分类执行对应杀菌要求",
            "组胺 ≤100 mg/100g（鱼类罐头）；锡 ≤250 mg/kg（镀锡薄钢板罐）",
            "铅 ≤1.0 mg/kg；不得添加防腐剂（按 GB 2760 罐头类别）"
        ),
        howToPick = "胀罐、锈蚀、破损的罐头不要买；看钠含量。",
        related = listOf("GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19299", year = "2015",
        title = "食品安全国家标准 果冻", category = "零食", kind = "强制性国家标准",
        scope = "果冻的技术要求。",
        keyPoints = listOf(
            "二氧化硫残留量 ≤0.35 g/kg（以 SO₂ 计）",
            "菌落总数 n=5、c=2、m=10³、M=10⁴ CFU/g；霉菌 ≤50 CFU/g",
            "铅 ≤1.0 mg/kg；不得使用非食用色素"
        ),
        howToPick = "儿童食用注意呛噎风险；看是否加糖多。",
        related = listOf("GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2759", year = "2015",
        title = "食品安全国家标准 冷冻饮品", category = "冷饮", kind = "强制性国家标准",
        scope = "冰淇淋、雪糕等冷冻饮品的技术要求。",
        keyPoints = listOf(
            "微生物限量",
            "蛋白、脂肪等按类别",
            "添加剂符合 GB 2760"
        ),
        howToPick = "看糖与脂肪；雪糕与冰淇淋分类不同，营养差很多。",
        related = listOf("GB 2760", "GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19295", year = "2011",
        title = "食品安全国家标准 速冻面米制品", category = "速冻", kind = "强制性国家标准",
        scope = "速冻饺子、汤圆等面米制品。",
        keyPoints = listOf(
            "菌落总数 n=5、c=1、m=10⁴、M=10⁵ CFU/g（生制品）",
            "过氧化值 ≤0.25 g/100g（含油脂馅料）",
            "需在 -18℃ 以下贮存运输，不得反复冻融"
        ),
        howToPick = "看馅料配料与钠；冷链中断的速冻品风险更高。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    ),
    FoodStandard(
        code = "GB 2713", year = "2015",
        title = "食品安全国家标准 淀粉制品", category = "豆制品/淀粉", kind = "强制性国家标准",
        scope = "粉丝粉条等淀粉制品。",
        keyPoints = listOf(
            "二氧化硫残留 ≤0.03 g/kg（淀粉制品）",
            "铝的残留量 ≤200 mg/kg（粉丝粉条等，按 GB 2760 铝限量）",
            "铅 ≤0.5 mg/kg；菌落总数按品类设限"
        ),
        howToPick = "选配料简单的；发霉结块的不要买。",
        related = listOf("GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2712", year = "2014",
        title = "食品安全国家标准 豆制品", category = "豆制品", kind = "强制性国家标准",
        scope = "豆制品的技术要求。",
        keyPoints = listOf(
            "蛋白质有下限（豆浆 ≥2.0 g/100g 等，按品类）",
            "铅 ≤0.5 mg/kg；黄曲霉毒素 B1 ≤5 μg/kg（豆类制品）",
            "非发酵豆制品菌落总数按品类设限"
        ),
        howToPick = "鲜豆制品注意冷藏与保质期；调味豆干钠往往很高。",
        related = listOf("GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2730", year = "2015",
        title = "食品安全国家标准 腌腊肉制品", category = "肉类", kind = "强制性国家标准",
        scope = "腊肉、火腿等腌腊肉制品。",
        keyPoints = listOf(
            "过氧化值（以脂肪计）≤0.5 g/100g，酸价 ≤4 mg/g（腊肉等）",
            "亚硝酸盐残留 ≤30 mg/kg",
            "水分活度或水分含量有上限要求"
        ),
        howToPick = "腌腊制品钠和脂肪高，偶尔吃；看是否有哈喇味。",
        related = listOf("GB 2726", "GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 10133", year = "2014",
        title = "食品安全国家标准 动物性水产制品", category = "水产", kind = "强制性国家标准",
        scope = "动物性水产制品的技术要求。",
        keyPoints = listOf(
            "对不同加工方式的水产制品分别规定",
            "微生物与污染物有限量"
        ),
        howToPick = "看加工方式与贮存条件；即食与需加热的要求不同。",
        related = listOf("GB 2733"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB/T 11761", year = "",
        title = "芝麻", category = "粮油", kind = "推荐性国家标准",
        scope = "芝麻的质量要求。",
        keyPoints = listOf(
            "按纯度、色泽等分级",
            "油脂与芝麻酱原料常引用"
        ),
        howToPick = "芝麻酱看是否纯芝麻、有无掺油掺盐。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "年份以公开目录为准"
    )
)
