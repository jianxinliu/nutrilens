package com.nutrilens.engine

/** 主食、烘焙、零食、速冻与豆制品。 */
internal val FOOD_STANDARDS_STAPLE: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 2715", year = "2016",
        title = "食品安全国家标准 粮食", category = "主食", kind = "强制性国家标准",
        scope = "谷物粮食的卫生要求。",
        keyPoints = listOf(
            "感官与水分等",
            "真菌毒素、污染物适用相关限量标准"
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
            "微生物与酸价、过氧化值等",
            "食品添加剂应符合 GB 2760"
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
            "水分、酸价等",
            "微生物限量",
            "添加剂符合 GB 2760"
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
            "水分、酸价、过氧化值",
            "微生物限量",
            "油炸与非油炸工艺不同"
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
            "过氧化值、酸价等油脂指标",
            "真菌毒素适用 GB 2761",
            "开口与带壳要求不同"
        ),
        howToPick = "闻是否哈喇味；霉变坚果不要吃。",
        related = listOf("GB 2761", "GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 7098", year = "2015",
        title = "食品安全国家标准 罐头食品", category = "罐头", kind = "强制性国家标准",
        scope = "罐头食品的技术要求。",
        keyPoints = listOf(
            "商业无菌等关键要求",
            "感官与污染物限量",
            "按内容物分类"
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
            "凝胶剂等添加剂应符合 GB 2760",
            "微生物限量"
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
            "水分、过氧化值等",
            "微生物限量",
            "馅料与面皮要求"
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
            "铝残留等关注点（与添加剂使用相关）",
            "感官与水分",
            "微生物限量"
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
            "按发酵/非发酵等分类",
            "蛋白质等指标",
            "微生物与污染物限量"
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
            "过氧化值、酸价等",
            "亚硝酸盐等限量",
            "微生物要求"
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
