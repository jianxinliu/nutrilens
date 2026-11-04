package com.nutrilens.engine

/** 饮料、饮用水、酒类、油脂蜂蜜与包装材料。 */
internal val FOOD_STANDARDS_DRINK: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 7101", year = "2022",
        title = "食品安全国家标准 饮料", category = "饮料", kind = "强制性国家标准",
        scope = "饮料的通用卫生与感官要求。",
        keyPoints = listOf(
            "果汁饮料果汁含量 ≥10%（以质量计）；茶饮料茶多酚 ≥300 mg/kg（绿茶）",
            "蛋白质饮料蛋白质 ≥0.5 g/100mL（含乳饮料按 GB/T 21732 更严）",
            "菌落总数 n=5、c=2、m=100、M=10⁴ CFU/mL（按品类）"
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
            "纯净水电导率（25℃）≤10 μS/cm",
            "溴酸盐 ≤0.01 mg/L；亚硝酸盐 ≤0.005 mg/L",
            "不得检出致病菌；大肠菌群 n=5、c=0、m=0/100 mL"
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
            "须有一项界限指标达标：偏硅酸 ≥25 mg/L、锶 ≥0.2 mg/L、锂 ≥0.2 mg/L、硒 ≥0.01 mg/L 等",
            "溴酸盐 ≤0.01 mg/L；总砷 ≤0.01 mg/L",
            "必须在水源地灌装，不得异地灌装"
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
            "甲醇 ≤400 mg/L（粮谷类发酵酒）；展青霉素 ≤50 μg/kg（苹果酒/山楂酒）",
            "甲醛 ≤2.0 mg/L（啤酒）；二氧化硫残留按品类",
            "商业无菌（除啤酒等活菌型外）"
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
            "甲醇 ≤0.6 g/L（粮谷类）、≤2.0 g/L（其他原料）",
            "氰化物 ≤8.0 mg/L（木薯等原料）；铅 ≤0.5 mg/kg",
            "不得添加食用酒精以外的非发酵呈色呈味物质（按品类）"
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
            "酸价 ≤3 mg KOH/g（精炼植物油）、≤4 mg KOH/g（压榨油）",
            "过氧化值 ≤0.25 g/100g；浸出油溶剂残留 ≤20 mg/kg",
            "黄曲霉毒素 B1：花生油 ≤20 μg/kg，其他 ≤10 μg/kg"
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
            "果糖和葡萄糖合计 ≥60 g/100g",
            "蔗糖 ≤5 g/100g；水分 ≤20 g/100g",
            "羟甲基糠醛 ≤40 mg/kg；不得添加糖浆或增稠剂"
        ),
        howToPick = "价格异常低的蜂蜜需警惕掺糖；看蜜源与企业信息。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    ),
    FoodStandard(
        code = "GB 19302", year = "2025",
        title = "食品安全国家标准 发酵乳", category = "乳制品", kind = "强制性国家标准",
        scope = "发酵乳的技术要求（与通用乳品组交叉引用）。",
        keyPoints = listOf(
            "酸乳蛋白质 ≥2.9 g/100g，风味酸乳 ≥2.3 g/100g",
            "未杀菌型产品乳酸菌数 ≥1×10⁶ CFU/g",
            "仅用嗜热链球菌和保加利亚乳杆菌发酵的才能叫「酸乳」"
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
            "蛋白质 ≥2.9 g/100g，非脂乳固体 ≥8.1 g/100g，脂肪 ≥3.1 g/100g（全脂）",
            "菌落总数 n=5、c=2、m=5×10⁴、M=10⁵ CFU/mL；大肠菌群 n=5、c=2、m=1、M=5 CFU/mL",
            "仅限冷藏销售，须经巴氏杀菌"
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
            "蛋白质 ≥2.9 g/100g，非脂乳固体 ≥8.1 g/100g",
            "全脂灭菌乳脂肪 ≥3.1 g/100g；仅以生牛（羊）乳为原料，可复原乳但须标注",
            "商业无菌；酸度 12–18 °T"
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
