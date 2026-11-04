package com.nutrilens.engine

/** 饮料、饮用水、酒类、油脂蜂蜜与包装材料。 */
internal val FOOD_STANDARDS_DRINK: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 7101", year = "2022",
        title = "食品安全国家标准 饮料", category = "饮料", kind = "强制性国家标准",
        scope = "饮料的通用卫生与感官要求。",
        keyPoints = listOf(
            "按饮料类别分别规定",
            "微生物与污染物限量",
            "食品添加剂应符合 GB 2760"
        ),
        howToPick = "看配料和营养成分表里的糖与钠；饮料不等于果汁或奶。",
        related = listOf("GB 17325", "GB 19298"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19298", year = "2014",
        title = "食品安全国家标准 包装饮用水", category = "饮用水", kind = "强制性国家标准",
        scope = "包装饮用水的技术要求。",
        keyPoints = listOf(
            "电导率、耗氧量等水质指标",
            "微生物限量",
            "标签应标明水源类型等"
        ),
        howToPick = "纯净水、天然矿泉水、其他饮用水执行要求不同；按需求选择。",
        related = listOf("GB 8537"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 8537", year = "2018",
        title = "食品安全国家标准 饮用天然矿泉水", category = "饮用水", kind = "强制性国家标准",
        scope = "饮用天然矿泉水的界限指标与限量指标。",
        keyPoints = listOf(
            "界限指标（锂、锶等）决定是否可称天然矿泉水",
            "污染物与微生物限量",
            "包装与标签要求"
        ),
        howToPick = "不是所有瓶装水都是矿泉水；看是否标注矿物质界限指标。",
        related = listOf("GB 19298"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 17325", year = "2005",
        title = "食品安全国家标准 食品工业用浓缩果蔬汁（浆）", category = "饮料原料", kind = "强制性国家标准",
        scope = "浓缩果蔬汁（浆）的技术要求。",
        keyPoints = listOf(
            "可溶性固形物等指标",
            "卫生要求",
            "用于饮料加工原料"
        ),
        howToPick = "成品果汁看是否「100%果汁」及执行标准；浓缩还原要看标签。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "年份较旧，是否有替代标准以最新目录为准"
    ),
    FoodStandard(
        code = "GB 2758", year = "2012",
        title = "食品安全国家标准 发酵酒及其配制酒", category = "酒类", kind = "强制性国家标准",
        scope = "发酵酒（如啤酒、黄酒）及其配制酒的卫生要求。",
        keyPoints = listOf(
            "酒精度、甲醇等限量",
            "微生物与污染物要求",
            "与蒸馏酒标准区分"
        ),
        howToPick = "看酒精度与配料；配制酒可能加糖和香精。",
        related = listOf("GB 2757"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2757", year = "2012",
        title = "食品安全国家标准 蒸馏酒及其配制酒", category = "酒类", kind = "强制性国家标准",
        scope = "蒸馏酒（如白酒）及其配制酒的卫生要求。",
        keyPoints = listOf(
            "甲醇等安全指标",
            "酒精度标示",
            "固形物等（以文本为准）"
        ),
        howToPick = "白酒看香型与执行标准；配制酒与纯粮固态发酵酒不是同一类。",
        related = listOf("GB 2758"),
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
        howToPick = "看糖与脂肪。",
        related = listOf("GB 2760", "GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2716", year = "2018",
        title = "食品安全国家标准 植物油", category = "油脂", kind = "强制性国家标准",
        scope = "食用植物油的技术要求。",
        keyPoints = listOf(
            "酸价、过氧化值等是关键指标",
            "不得混入非食用油脂",
            "标签应标明工艺与原料"
        ),
        howToPick = "选原料清晰、气味正常的油；避免高温反复用油。",
        related = listOf("GB 28050"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 14963", year = "2011",
        title = "食品安全国家标准 蜂蜜", category = "甜味", kind = "强制性国家标准",
        scope = "蜂蜜的定义与技术要求。",
        keyPoints = listOf(
            "不得添加或掺入糖类等物质冒充蜂蜜",
            "果糖葡萄糖、蔗糖、水分等有指标",
            "兽药残留等有要求"
        ),
        howToPick = "价格异常低的蜂蜜需警惕掺糖；看蜜源与企业信息。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    ),
    FoodStandard(
        code = "GB 19302", year = "2010",
        title = "食品安全国家标准 发酵乳", category = "乳制品", kind = "强制性国家标准",
        scope = "发酵乳的技术要求（与通用乳品组交叉引用）。",
        keyPoints = listOf(
            "酸乳、风味发酵乳分类不同",
            "蛋白质有下限"
        ),
        howToPick = "控糖优先选原味酸乳。",
        related = listOf("GB 25190"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 19645", year = "2010",
        title = "食品安全国家标准 巴氏杀菌乳", category = "乳制品", kind = "强制性国家标准",
        scope = "巴氏杀菌乳的技术要求（与通用乳品组交叉引用）。",
        keyPoints = listOf(
            "需冷藏",
            "蛋白质有下限"
        ),
        howToPick = "常温货架一般不是巴氏杀菌乳。",
        related = listOf("GB 25190"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 25190", year = "2010",
        title = "食品安全国家标准 灭菌乳", category = "乳制品", kind = "强制性国家标准",
        scope = "灭菌乳的技术要求（与通用乳品组交叉引用）。",
        keyPoints = listOf(
            "常温保存",
            "蛋白质有下限"
        ),
        howToPick = "配料只有生牛乳更接近原奶。",
        related = listOf("GB 25191"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 31603", year = "2018",
        title = "食品安全国家标准 食品接触用纸和纸板材料及制品", category = "包装", kind = "强制性国家标准",
        scope = "食品接触用纸和纸板的安全要求。",
        keyPoints = listOf(
            "迁移物与微生物等限量",
            "不直接决定食品营养",
            "包装材料合规是基本要求"
        ),
        howToPick = "一般消费者很少直接核对；出现异味油墨味需警惕。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "与具体食品标准配合理解，非选购主标准"
    ),
    FoodStandard(
        code = "GB 4806.1", year = "2016",
        title = "食品安全国家标准 食品接触材料及制品通用安全要求", category = "包装", kind = "强制性国家标准",
        scope = "食品接触材料及制品的通用安全要求。",
        keyPoints = listOf(
            "迁移限量与标签标识",
            "涵盖塑料、金属、橡胶等大类"
        ),
        howToPick = "选正规餐具与包装即可；本条偏材料安全，不是食品本体标准。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "细分材料另有 GB 4806 系列"
    )
)
