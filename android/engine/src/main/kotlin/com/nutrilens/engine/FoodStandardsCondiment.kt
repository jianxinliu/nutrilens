package com.nutrilens.engine

/** 调味品、肉蛋水产、油脂、蜂蜜、饮料与酒类。 */
internal val FOOD_STANDARDS_CONDIMENT: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 2717", year = "2018",
        title = "食品安全国家标准 酱油", category = "调味品", kind = "强制性国家标准",
        scope = "酿造酱油与配制酱油的技术要求。",
        keyPoints = listOf(
            "氨基酸态氮（以氮计）：特级 ≥0.80、一级 ≥0.70、二级 ≥0.55、三级 ≥0.40 g/100mL",
            "总酸（以乳酸计）≤2.5 g/100mL；可溶性无盐固形物按等级有下限",
            "铵盐（以氮计）≤氨基酸态氮的 30%"
        ),
        grades = "特级/一级/二级/三级等（按氨基酸态氮等划分，以标准文本为准）",
        howToPick = "优先选标注「酿造酱油」且氨基酸态氮较高的；配制酱油会用酸水解植物蛋白等。",
        related = listOf("GB 2719", "GB 18186"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2719", year = "2018",
        title = "食品安全国家标准 食醋", category = "调味品", kind = "强制性国家标准",
        scope = "酿造食醋与配制食醋的技术要求。",
        keyPoints = listOf(
            "总酸（以乙酸计）≥3.5 g/100mL（酿造食醋）",
            "不挥发酸（以乳酸计）≥0.5 g/100mL（固态发酵）",
            "不得使用冰乙酸勾兑冒充酿造食醋"
        ),
        howToPick = "选「酿造食醋」并看总酸含量；陈醋、香醋风味不同但都要符合食醋标准。",
        related = listOf("GB 2717"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2720", year = "2015",
        title = "食品安全国家标准 味精", category = "调味品", kind = "强制性国家标准",
        scope = "谷氨酸钠等味精产品的技术要求。",
        keyPoints = listOf(
            "谷氨酸钠 ≥99.0%（99% 味精）、≥80.0%（含盐味精）",
            "透光率、水分、氯化物等有对应指标",
            "不得掺入非食用物质"
        ),
        howToPick = "味精本身是合法调味料；控钠时注意总盐摄入，不必单独妖魔化味精。",
        related = listOf("GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2721", year = "2015",
        title = "食品安全国家标准 食用盐", category = "调味品", kind = "强制性国家标准",
        scope = "食用盐的感官与理化指标。",
        keyPoints = listOf(
            "氯化钠 ≥97.0 g/100g（精制盐）、≥91.2 g/100g（日晒盐）",
            "加碘盐碘含量 18–33 mg/kg（各省可在此范围调整）",
            "铅 ≤2 mg/kg、砷 ≤0.5 mg/kg、镉 ≤0.5 mg/kg"
        ),
        howToPick = "日常选加碘盐即可；高血压关注的是总钠，不单是盐的种类。",
        related = listOf("GB 26878"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "加碘相关要求以现行食盐加碘规定为准"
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
        code = "GB 2733", year = "2015",
        title = "食品安全国家标准 鲜、冻动物性水产品", category = "水产", kind = "强制性国家标准",
        scope = "鲜、冻动物性水产品的卫生与感官要求。",
        keyPoints = listOf(
            "挥发性盐基氮：海水鱼 ≤15 mg/100g，淡水鱼 ≤20 mg/100g",
            "组胺：鲐鱼等高组胺鱼类 ≤100 mg/100g",
            "铅 ≤0.5 mg/kg、镉 ≤0.1 mg/kg（鱼类）"
        ),
        howToPick = "买鲜鱼看眼睛清澈、腮色与气味；冻品注意冰衣比例与解冻后状态。",
        related = listOf("GB 2762", "GB 10133"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2707", year = "2016",
        title = "食品安全国家标准 鲜（冻）畜、禽产品", category = "肉类", kind = "强制性国家标准",
        scope = "鲜、冻畜禽产品的卫生要求。",
        keyPoints = listOf(
            "感官、挥发性盐基氮等",
            "不得注水注胶等（按监管要求）"
        ),
        howToPick = "看检疫与冷链；肉色异常、出水过多需警惕。",
        related = listOf("GB 2726", "GB 2762"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2726", year = "2016",
        title = "食品安全国家标准 熟肉制品", category = "肉类", kind = "强制性国家标准",
        scope = "熟肉制品的技术要求。",
        keyPoints = listOf(
            "亚硝酸盐残留量 ≤30 mg/kg（以亚硝酸钠计）",
            "肉灌肠淀粉 ≤10 g/100g；蛋白质有下限（按品类）",
            "菌落总数与大菌群按品类设 n/c/m/M"
        ),
        howToPick = "看钠含量与配料；火腿肠等深加工产品往往钠和添加剂更多。",
        related = listOf("GB 2707", "GB 2760"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    ),
    FoodStandard(
        code = "GB 2749", year = "2015",
        title = "食品安全国家标准 蛋与蛋制品", category = "蛋类", kind = "强制性国家标准",
        scope = "鲜蛋与蛋制品的技术要求。",
        keyPoints = listOf(
            "铅 ≤0.2 mg/kg；无机砷 ≤0.05 mg/kg",
            "菌落总数与大肠菌群按品类设限（再制蛋、干蛋制品不同）",
            "不得使用苏丹红等非食用物质"
        ),
        howToPick = "鲜蛋看壳完整性与贮存；皮蛋等再制蛋关注工艺与钠。",
        related = listOf("GB 2762"),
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
        howToPick = "选原料清晰、气味正常的油；高温反复用油不利健康，与执行标准无关但很重要。",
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
        howToPick = "价格异常低的「蜂蜜」需警惕掺糖；看是否有蜜源说明与正规企业信息。",
        related = listOf(),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "是否已有更新版以最新目录为准"
    ),
    FoodStandard(
        code = "GB 7101", year = "2022",
        title = "食品安全国家标准 饮料", category = "饮料", kind = "强制性国家标准",
        scope = "饮料（含蛋白饮料、植物饮料等）的通用卫生与感官要求。",
        keyPoints = listOf(
            "果汁饮料果汁含量 ≥10%（以质量计）；茶饮料茶多酚 ≥300 mg/kg（绿茶）",
            "蛋白质饮料蛋白质 ≥0.5 g/100mL（含乳饮料按 GB/T 21732 更严）",
            "菌落总数 n=5、c=2、m=100、M=10⁴ CFU/mL（按品类）"
        ),
        howToPick = "看配料和营养成分表里的糖与钠；「饮料」不等于「果汁」或「奶」。",
        related = listOf("GB 17325", "GB 7101"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
        pending = "与细分饮料标准配合使用，具体品类以标签执行标准为准"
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
        howToPick = "纯净水、天然矿泉水、其他饮用水执行要求不同；看水源与矿物质含量是否符合自己需求。",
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
            "甲醇等安全指标",
            "酒精度标示",
            "固形物等（以文本为准）"
        ),
        howToPick = "白酒看香型与执行标准；配制酒与纯粮固态发酵酒不是同一类。",
        related = listOf("GB 2758"),
        sources = listOf("国家卫生健康委 食品安全国家标准目录", "国家标准全文公开系统 openstd.samr.gov.cn"),
    )
)
