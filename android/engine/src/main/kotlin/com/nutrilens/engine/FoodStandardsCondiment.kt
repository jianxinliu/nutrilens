package com.nutrilens.engine

/** 调味品、肉蛋水产、油脂、蜂蜜、饮料与酒类。 */
internal val FOOD_STANDARDS_CONDIMENT: List<FoodStandard> = listOf(
    FoodStandard(
        code = "GB 2717", year = "2018",
        title = "食品安全国家标准 酱油", category = "调味品", kind = "强制性国家标准",
        scope = "酿造酱油与配制酱油的技术要求。",
        keyPoints = listOf(
            "氨基酸态氮是区分品质的关键指标",
            "酿造酱油与配制酱油标识不同",
            "总酸、铵盐等有限量要求"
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
            "总酸是主要指标",
            "酿造食醋与配制食醋标识不同",
            "不得用冰醋酸等直接配制冒充酿造醋（以标准文本为准）"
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
            "谷氨酸钠含量有下限",
            "水分、氯化物等有指标"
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
            "氯化钠含量有要求",
            "碘盐按加碘相关规定执行",
            "杂质与污染物限量"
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
            "感官应新鲜无异味",
            "挥发性盐基氮等指标",
            "污染物限量适用 GB 2762"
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
            "按酱卤、熏烤、油炸、蒸煮等分类",
            "微生物与污染物限量",
            "添加剂使用应符合 GB 2760"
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
            "鲜蛋感官与卫生指标",
            "再制蛋、冰蛋等分类要求不同"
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
            "酸价、过氧化值等是关键指标",
            "不得混入非食用油脂",
            "标签应标明工艺（压榨/浸出）与原料"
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
            "不得添加或掺入糖类等物质冒充蜂蜜",
            "果糖葡萄糖含量、蔗糖、水分等有指标",
            "兽药残留等有要求"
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
            "按饮料类别分别规定",
            "微生物与污染物限量",
            "食品添加剂应符合 GB 2760"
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
            "电导率、耗氧量等水质指标",
            "微生物限量",
            "标签应标明水源类型等"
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
            "界限指标（锂、锶等）决定是否可称天然矿泉水",
            "污染物与微生物限量",
            "包装与标签要求"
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
    )
)
