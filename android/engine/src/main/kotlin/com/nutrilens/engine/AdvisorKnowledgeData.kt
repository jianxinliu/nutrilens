package com.nutrilens.engine

/**
 * 顾问知识库内置条目（MVP）。
 *
 * 口径：面向普通消费者的公开摘要；数值以原文/权威机构为准，未逐条核对全文的写清「摘要」。
 * 不做诊断、不开药、不推销单一流派。后续扩容只改本文件 + 单测。
 */
internal object AdvisorKnowledgeData {

    val all: List<AdvisorKnowledgeEntry> = listOf(
        // ── 饮食流派 ──────────────────────────────────────
        AdvisorKnowledgeEntry(
            id = "mediterranean",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "地中海饮食",
            aliases = listOf("地中海", "Mediterranean", "地中海式饮食"),
            summary = "以蔬果、全谷、豆类、橄榄油、鱼类为主，红肉与加工食品少；证据较充分，长期可执行性强。",
            principles = listOf(
                "主食偏全谷杂粮，每餐有蔬菜",
                "脂肪主要来自橄榄油、坚果、鱼类",
                "乳品适量、红肉少、加工肉更少",
                "可适量发酵食品与红酒（不喝酒者不必开始喝）"
            ),
            whoFits = listOf("想改善血脂与长期心血管风险的人", "需要可持续、不太极端的均衡模式"),
            risks = listOf("不是无油饮食，仍需控制总量", "照搬「红酒有益」可能过量饮酒"),
            howToPractice = listOf(
                "炒菜油优先橄榄油或菜籽油，少油炸",
                "每周吃鱼 1–2 次，红肉换成禽/豆制品",
                "零食用一小把坚果替代糕点"
            ),
            evidence = "多个大型队列与干预研究支持心血管获益；证据相对强。摘要口径，细节以指南与综述为准。",
            sources = listOf("中国居民膳食指南（2022）均衡膳食原则", "WHO 健康饮食建议", "美国心脏协会/地中海饮食相关研究综述"),
            related = listOf("dash", "anti_inflammatory", "cns_dietary_guidelines_2022")
        ),
        AdvisorKnowledgeEntry(
            id = "dash",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "DASH 饮食",
            aliases = listOf("DASH", "得舒饮食", "控压饮食"),
            summary = "为降血压设计：多蔬果奶豆坚果、限钠与添加糖；与地中海接近，但更强调控盐。",
            principles = listOf(
                "蔬菜水果充足，全谷作主食",
                "低脂乳、瘦肉/禽鱼、豆类与坚果",
                "明显限制钠、含糖饮料与甜点",
                "控制饱和脂肪与红肉加工肉"
            ),
            whoFits = listOf("血压偏高或有家族史、想先从饮食控盐的人", "需要结构化「少盐多钾」模板的人"),
            risks = listOf("已有肾病等需限钾/限蛋白时，不可照搬多蔬果高钾建议，应遵医嘱", "突然大幅减盐可能影响口味依从"),
            howToPractice = listOf(
                "先把餐桌盐和酱料减半，用香料代替",
                "零食换成水果或无盐坚果",
                "加工肉、腌制菜换成新鲜肉蛋豆"
            ),
            evidence = "临床试验显示可降低血压；证据较强。慢性病人群需个体化。",
            sources = listOf("NIH/NHLBI DASH 饮食说明", "中国高血压防治相关膳食建议", "中国居民膳食指南（2022）控盐要点"),
            related = listOf("mediterranean", "cns_dietary_guidelines_2022", "hydration")
        ),
        AdvisorKnowledgeEntry(
            id = "low_carb",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "控碳水饮食",
            aliases = listOf("低碳", "低碳水", "low carb", "低碳饮食", "减碳水"),
            summary = "减少精制主食与糖，提高蛋白与非淀粉蔬菜比例；强度可从轻度控糖到较严格低碳不等。",
            principles = listOf(
                "先砍含糖饮料、甜点、精制主食",
                "保留非淀粉蔬菜与适量优质蛋白",
                "不是「完全不吃碳」，多数人从减精制碳开始更可持续"
            ),
            whoFits = listOf("血糖/腰围管理、精制碳摄入偏高的人", "短期想降低餐后血糖波动的人"),
            risks = listOf("过严可能导致纤维不足、便秘、运动表现下降", "糖尿病用药者突然大减碳有低血糖风险，需医生指导"),
            howToPractice = listOf(
                "主食换成一半全谷/杂豆，另一半原量减少",
                "用蔬菜和蛋白垫饱，而不是靠油",
                "先坚持 2–4 周轻度控碳，再决定是否加严"
            ),
            evidence = "短期体重与血糖指标常有改善；长期获益取决于整体食物质量与能否坚持，证据中等。",
            sources = listOf("中国居民膳食指南（2022）限制添加糖", "WHO 游离糖摄入指南（2015）", "糖尿病医学营养治疗共识类公开摘要"),
            related = listOf("keto", "high_protein", "cns_sugar_salt_oil")
        ),
        AdvisorKnowledgeEntry(
            id = "keto",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "生酮饮食",
            aliases = listOf("生酮", "ketogenic", "keto", "生酮疗法"),
            summary = "极低碳、中高脂，使身体进入酮症；医疗场景有严格适应证，日常减脂需谨慎、不宜长期自行极端执行。",
            principles = listOf(
                "碳水通常压得很低，脂肪供能占比显著升高",
                "需要监测反应与营养齐全，不是随便「多吃肉多吃油」",
                "与轻度控碳不是同一强度"
            ),
            whoFits = listOf("在医生/临床营养师监督下的特定医疗需求", "能接受严格监测、短期试验且无禁忌证者（仍建议专业指导）"),
            risks = listOf(
                "初期可有乏力、便秘、口臭、电解质紊乱",
                "血脂异常、胆囊问题、孕哺、青少年、肾功能异常等不宜自行尝试",
                "难长期坚持，反弹与社交成本高"
            ),
            howToPractice = listOf(
                "若只是减脂，优先轻度控碳+高蛋白，而不是直接生酮",
                "确需尝试须先排除禁忌并有监测方案",
                "保证非淀粉蔬菜与水分、钠钾镁摄入"
            ),
            evidence = "癫痫等医疗用途有证据；作为大众长期饮食模式证据与安全性争议更大，不应默认推荐。",
            sources = listOf("临床生酮治疗相关综述/指南公开摘要", "中国居民膳食指南（2022）均衡膳食原则", "WHO 健康饮食建议"),
            related = listOf("low_carb", "high_protein")
        ),
        AdvisorKnowledgeEntry(
            id = "intermittent_fasting",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "间歇性禁食 / 轻断食",
            aliases = listOf("轻断食", "间歇性禁食", "16:8", "5:2", "IF", "时间限制进食", "TRE"),
            summary = "用进食窗口管理总能量，常见 16:8 或 5:2；效果关键仍是吃什么与总量，不是「饿就一定更健康」。",
            principles = listOf(
                "在设定窗口内正常吃饭，窗口外不摄入能量饮料/零食",
                "窗口内仍要保证蛋白、蔬果与主食质量",
                "可与控碳或地中海搭配，但不要叠加到极端"
            ),
            whoFits = listOf("晚餐偏晚、零食多、需要简化进食节奏的人", "能保证窗口内营养充足者"),
            risks = listOf("孕哺、成长中儿童青少年、进食障碍史、低血糖风险者不宜", "窗口内暴饮暴食会抵消效果"),
            howToPractice = listOf(
                "先试 12:12 或 14:10，再考虑 16:8",
                "把早餐或夜宵问题餐次收进窗口，而不是硬饿",
                "训练日保证窗口内有足够碳水与蛋白"
            ),
            evidence = "对体重的效果大体与限能量饮食相近；个体差异大，证据中等。",
            sources = listOf("时间限制进食相关综述公开摘要", "中国居民膳食指南（2022）规律进餐", "NHS/NIH 对间歇性禁食的公众说明类材料"),
            related = listOf("meal_rhythm", "low_carb", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "vegetarian_flexitarian",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "素食 / 弹性素",
            aliases = listOf("素食", "纯素", "蛋奶素", "弹性素", "植物为主", "plant based", "vegetarian", "vegan"),
            summary = "提高植物性食物比例；弹性素保留少量动物性食物，更易坚持。需关注蛋白、铁、钙、B12、DHA 等。",
            principles = listOf(
                "餐盘以蔬菜、全谷、豆类、坚果种子为主",
                "纯素必须规划 B12（及视情况维生素 D、钙、铁、ω-3）",
                "弹性素可保留鱼/蛋/奶，降低营养缺口风险"
            ),
            whoFits = listOf("伦理/环境动机、想减少红肉加工肉的人", "能接受豆制品与多样化植物蛋白者"),
            risks = listOf("只吃精制主食+油炸素食并不健康", "纯素儿童、孕妇需专业指导"),
            howToPractice = listOf(
                "每周先设 2–3 天「植物蛋白日」",
                "用豆腐、豆干、毛豆、扁豆替换部分红肉",
                "纯素者确认 B12 补充方案，不要靠偶然强化食品碰运气"
            ),
            evidence = "高质量植物为主模式与较好长期健康指标相关；关键是食物质量与营养齐全。",
            sources = listOf("中国居民膳食指南（2022）食物多样与大豆坚果", "Academy of Nutrition and Dietetics 素食立场摘要", "WHO 鼓励植物性食物的健康饮食建议"),
            related = listOf("mediterranean", "anti_inflammatory", "cns_dietary_guidelines_2022")
        ),
        AdvisorKnowledgeEntry(
            id = "high_protein",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "高蛋白增肌 / 控体重",
            aliases = listOf("高蛋白", "增肌饮食", "high protein", "蛋白优先"),
            summary = "在总能量合适的前提下提高优质蛋白比例，有助于饱腹、保肌肉；需搭配力量训练与足够蔬菜。",
            principles = listOf(
                "三餐都安排蛋白来源（蛋奶鱼禽豆等）",
                "并非越高越好，肾功能异常者需遵医嘱",
                "减脂期尤其要保住蛋白，避免只吃菜喝汤"
            ),
            whoFits = listOf("力量训练、减脂怕掉肌肉、早餐蛋白不足的人"),
            risks = listOf("用大量加工肉和蛋白棒硬凑并不理想", "忽视纤维与蔬果会导致便秘与微量营养素不足"),
            howToPractice = listOf(
                "每餐到手掌大小的蛋白食物",
                "训练后优先安排一餐含蛋白+主食",
                "用希腊酸奶、豆腐、鸡蛋补方便蛋白"
            ),
            evidence = "对饱腹与去脂保肌有较一致支持；具体克数因体重与训练量而异，需个体化。",
            sources = listOf("中国居民膳食营养素参考摄入量相关蛋白建议公开摘要", "运动营养共识类公开材料", "中国居民膳食指南（2022）鱼禽蛋瘦肉"),
            related = listOf("low_carb", "exercise", "cns_dietary_guidelines_2022")
        ),
        AdvisorKnowledgeEntry(
            id = "anti_inflammatory",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "抗炎饮食",
            aliases = listOf("抗炎", "anti-inflammatory", "抗炎饮食模式"),
            summary = "强调蔬果、全谷、深海鱼、橄榄油与香料，减少超加工食品与糖油；与地中海高度重叠，不是特效药菜单。",
            principles = listOf(
                "颜色多样的植物性食物打底",
                "ω-3 来源（鱼类/部分种子）替代部分红肉",
                "少甜饮、少油炸与超加工零食"
            ),
            whoFits = listOf("想改善整体饮食质量、减少炎症相关风险因素的人"),
            risks = listOf("「抗炎」被营销滥用，单靠某一种超级食物无效", "有自身免疫等疾病仍须医疗管理"),
            howToPractice = listOf(
                "每周至少两餐以深色蔬菜+鱼/豆为主",
                "用香料与醋调味，少依赖糖酱",
                "把「抗炎」落到少超加工，而不是买保健品"
            ),
            evidence = "作为整体饮食模式有中等支持；单食物/补剂证据常弱。",
            sources = listOf("地中海/植物为主饮食与炎症标志物研究综述摘要", "中国居民膳食指南（2022）", "WHO 限制游离糖与超加工相关建议"),
            related = listOf("mediterranean", "vegetarian_flexitarian", "cns_sugar_salt_oil")
        ),

        // ── 生活方式 ──────────────────────────────────────
        AdvisorKnowledgeEntry(
            id = "sleep",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "睡眠与饮食",
            aliases = listOf("睡眠", "失眠", "熬夜", "睡不够"),
            summary = "睡眠不足会推高饥饿感与高热量食物偏好，也影响血糖与恢复；先稳住作息，再谈严格节食。",
            principles = listOf(
                "成年人多数需要规律的 7 小时左右睡眠（个体有差）",
                "睡前重餐、酒精与咖啡因会破坏睡眠质量",
                "睡眠债会让减肥和控糖更难"
            ),
            whoFits = listOf("减脂平台期、晚间暴食、倒班但想改善节律的人"),
            risks = listOf("用酒精助眠会降低睡眠质量", "严重失眠或呼吸暂停需医疗评估"),
            howToPractice = listOf(
                "固定起床时间，比纠结几点睡更有效",
                "晚餐与睡觉留出 2–3 小时缓冲",
                "下午后减少咖啡因，卧室避光避手机"
            ),
            evidence = "睡眠限制与食欲激素、能量摄入变化有研究支持；因果与个体差异仍在。",
            sources = listOf("CDC/NIH 睡眠时长公众建议", "中国居民膳食指南（2022）健康生活方式", "睡眠与肥胖关系综述公开摘要"),
            related = listOf("stress", "meal_rhythm", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "exercise",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "运动与饮食",
            aliases = listOf("运动", "锻炼", "健身", "力量训练", "有氧"),
            summary = "有氧改善心肺与能量消耗，力量训练保肌肉；饮食要匹配训练，不能只靠饿。",
            principles = listOf(
                "每周累积中等强度有氧 + 2 次以上抗阻更理想",
                "减脂期尤其要保留蛋白与训练",
                "运动不能为暴食「免责」"
            ),
            whoFits = listOf("久坐、减脂、增肌、控血糖人群"),
            risks = listOf("伤病、未控制的心血管疾病需先评估", "空腹高强度不适合所有人"),
            howToPractice = listOf(
                "先保证每周 150 分钟快走级活动",
                "深蹲/推拉等基础力量动作每周 2 次",
                "训练日在窗口内安排主食+蛋白"
            ),
            evidence = "体力活动对慢性病风险与体重管理证据充分。",
            sources = listOf("WHO 体力活动指南", "中国居民膳食指南（2022）动起来", "CDC 体力活动建议"),
            related = listOf("high_protein", "meal_rhythm", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "stress",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "压力与情绪化进食",
            aliases = listOf("压力", "情绪化进食", "焦虑吃东西", "压力大"),
            summary = "压力会推高高糖高脂零食需求；用规律餐次和可替代行为，比单纯靠意志力说「别吃」更有效。",
            principles = listOf(
                "先识别触发场景（加班、争吵、深夜屏幕）",
                "保证正餐蛋白与纤维，降低崩溃式觅食",
                "情绪问题严重时饮食建议不能替代心理支持"
            ),
            whoFits = listOf("压力大时狂吃、减肥反复的人"),
            risks = listOf("用极端节食惩罚自己常加重循环", "持续焦虑抑郁需专业帮助"),
            howToPractice = listOf(
                "触发时先喝水+延期 10 分钟再决定吃什么",
                "备好酸奶/水果/无盐坚果替代垃圾零食",
                "把「允许的零食规则」写清楚，避免全或无"
            ),
            evidence = "压力与进食行为关联有行为学研究支持；干预需个体化。",
            sources = listOf("APA/CDC 压力管理公众材料", "中国居民膳食指南（2022）心理与健康生活方式相关表述", "情绪化进食行为综述摘要"),
            related = listOf("sleep", "habit_building", "meal_rhythm")
        ),
        AdvisorKnowledgeEntry(
            id = "hydration",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "饮水",
            aliases = listOf("喝水", "饮水", "水分", "口渴"),
            summary = "白水为主，含糖饮料不算补水方案；具体量因气候、活动与个体而异，口渴与尿色是实用信号。",
            principles = listOf(
                "优先白水与淡茶，少含糖饮料",
                "高强度运动或高温需额外补水（必要时电解质）",
                "饮水过少影响状态，暴饮也无必要"
            ),
            whoFits = listOf("口唇干、尿色深、以甜饮代水的人"),
            risks = listOf("某些肾病/心衰需限水，遵医嘱", "用运动饮料日常代水会增加糖和钱"),
            howToPractice = listOf(
                "餐前餐后各一杯水，比死记毫升更易坚持",
                "含糖饮料换成无糖茶或气泡水",
                "在 App 饮食页记录饮水，观察自己的基线"
            ),
            evidence = "充足水分对生理功能重要；「一天必须八杯」是简化口号，个体差异大。",
            sources = listOf("中国居民膳食指南（2022）足量饮水", "EFSA/IOM 水适宜摄入量公开摘要", "WHO 限制含糖饮料相关建议"),
            related = listOf("cns_dietary_guidelines_2022", "exercise", "cns_sugar_salt_oil")
        ),
        AdvisorKnowledgeEntry(
            id = "meal_rhythm",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "进餐节律",
            aliases = listOf("进餐节律", "规律进餐", "不吃早餐", "夜宵", "三餐"),
            summary = "相对固定的三餐有助于能量与消化节律；长期不吃早餐+深夜加餐，更容易总能量失控。",
            principles = listOf(
                "尽量吃齐主要餐次，减少整段空白后暴食",
                "夜宵频繁时先看晚餐是否不足或睡眠是否太晚",
                "节律要贴合生活，不必追求完美时钟"
            ),
            whoFits = listOf("漏餐后暴食、夜宵党、三餐时间漂移的人"),
            risks = listOf("强制「必须吃早餐」而早上完全无食欲时，可先从易消化蛋白加轻主食起步", "倒班人群需单独方案"),
            howToPractice = listOf(
                "先固定起床后 1–2 小时内吃第一餐",
                "晚餐与睡觉间隔拉长，减少床前进食",
                "用 App 看近 7 天是否总缺某一餐"
            ),
            evidence = "规律进餐与较好代谢指标相关的观察证据较多；因果受生活方式混淆。",
            sources = listOf("中国居民膳食指南（2022）合理膳食与规律进餐", "时间营养学综述公开摘要"),
            related = listOf("intermittent_fasting", "sleep", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "habit_building",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "习惯养成",
            aliases = listOf("习惯", "坚持", "自律", "行为改变"),
            summary = "可持续的小改变优于短期极端计划；环境设计与反馈比单纯靠意志力更重要。",
            principles = listOf(
                "一次只改 1–2 个行为",
                "让健康选项更容易拿到（备菜、可见的水杯）",
                "用记录反馈，而不是完美主义"
            ),
            whoFits = listOf("总是「周一重新开始」、计划过大导致放弃的人"),
            risks = listOf("同时上生酮+轻断食+大运动量极易崩盘"),
            howToPractice = listOf(
                "本周只选：少甜饮 或 多一餐蔬菜 或 固定睡觉闹钟",
                "把目标写成「在什么场景做什么」",
                "用饮食记录看趋势，不盯单日完美"
            ),
            evidence = "行为科学对习惯回路与环境设计有较充分应用证据。",
            sources = listOf("行为改变与习惯形成公开综述/CDC 健康行为材料", "中国居民膳食指南（2022）实践建议取向"),
            related = listOf("meal_rhythm", "stress", "exercise")
        ),

        // ── 指南要点 ──────────────────────────────────────
        AdvisorKnowledgeEntry(
            id = "cns_dietary_guidelines_2022",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "中国居民膳食指南（2022）核心要点",
            aliases = listOf("膳食指南", "中国居民膳食指南", "膳食宝塔", "CNS 指南", "2022 指南"),
            summary = "食物多样、合理搭配，动起来，足量饮水；控盐控油控糖，少饮酒。本地 App 的膳食结构评估也按此精神落地。",
            principles = listOf(
                "食物多样，谷类为主，天天蔬果、常吃奶豆坚果",
                "鱼禽蛋瘦肉适量，少加工肉",
                "少盐少油，控糖限酒",
                "规律进餐，保持健康体重",
                "会烹会选会看标签"
            ),
            whoFits = listOf("中国健康成年人的一般膳食框架", "需要本土化、可执行建议的用户"),
            risks = listOf("特定疾病、孕哺、儿童等有专章/医疗指导，不能只用成人一般条款"),
            howToPractice = listOf(
                "对照 App「今日饮食」看缺蔬果/奶豆/全谷的哪一块",
                "购物先看配料表和营养成分表",
                "用本地知识库条目细化某一条（如控糖、饮水）"
            ),
            evidence = "国家层面膳食指导文件；本条目为面向消费者的核心摘要，不是全文。",
            sources = listOf("中国营养学会《中国居民膳食指南（2022）》", "国家卫健委相关公众解读材料"),
            related = listOf("cns_food_pagoda", "cns_sugar_salt_oil", "hydration", "meal_rhythm")
        ),
        AdvisorKnowledgeEntry(
            id = "cns_food_pagoda",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "平衡膳食宝塔要点",
            aliases = listOf("膳食宝塔", "平衡膳食宝塔", "宝塔"),
            summary = "底层是谷薯与蔬果，中层奶豆肉蛋，顶层油盐；量因人而异，结构比死记克数更重要。",
            principles = listOf(
                "主食包含全谷杂豆薯类",
                "蔬果量通常应明显高于肉",
                "奶类与大豆单独一层，不要被饮料替代",
                "油盐在塔尖，越少越好（在可口范围内）"
            ),
            whoFits = listOf("不知道一天大概怎么配餐的人"),
            risks = listOf("把宝塔克数当成所有人的精确处方会误导；活动量与生理阶段不同"),
            howToPractice = listOf(
                "一餐想象：半盘蔬菜、四分之一主食、四分之一蛋白",
                "每天尽量出现奶或豆",
                "油用看得见的勺，而不是瓶口猛倒"
            ),
            evidence = "宝塔是指南的图形化工具；数值以正式出版物为准。",
            sources = listOf("中国居民膳食指南（2022）平衡膳食宝塔", "中国营养学会公众解读"),
            related = listOf("cns_dietary_guidelines_2022", "mediterranean")
        ),
        AdvisorKnowledgeEntry(
            id = "cns_sugar_salt_oil",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "控盐控油控糖",
            aliases = listOf("控盐", "控油", "控糖", "少盐少油", "添加糖", "钠"),
            summary = "高钠、高油、高添加糖与慢性病风险相关；优先改酱料、烹饪用油和含糖饮料，往往比纠结某一口零食更有效。",
            principles = listOf(
                "钠：少用盐和酱，警惕隐形盐（腌制、加工肉、方便食品）",
                "油：总量控制，少油炸",
                "糖：少喝含糖饮料，甜品当偶尔"
            ),
            whoFits = listOf("血压偏高、血脂异常、龋齿、含糖饮料喝得多的人"),
            risks = listOf("儿童与老人口味与需求不同；疾病状态遵医嘱", "用大量代糖硬喝甜味可能维持甜食偏好"),
            howToPractice = listOf(
                "家里酱料改淡口，餐桌盐罐先拿走",
                "含糖饮料换成白水/无糖茶",
                "看标签：每 100g 糖与钠"
            ),
            evidence = "限钠、限游离糖的公共卫生证据较充分；油的质量与总量都重要。",
            sources = listOf("中国居民膳食指南（2022）", "WHO 钠与游离糖指南", "GB 28050 营养标签便于识别"),
            related = listOf("dash", "hydration", "cns_dietary_guidelines_2022")
        ),

        // ── 饮食流派（扩展）──────────────────────────────
        AdvisorKnowledgeEntry(
            id = "mind",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "MIND 饮食",
            aliases = listOf("MIND", "脑健康饮食", "地中海-DASH 干预神经退行"),
            summary = "融合地中海与 DASH，强调绿叶菜、浆果、坚果、橄榄油与鱼，少红肉甜点油炸；面向脑健康与认知维护的饮食模式摘要。",
            principles = listOf(
                "绿叶菜尽量天天有，其他蔬菜也充足",
                "浆果每周多次；坚果几乎每天一小把",
                "主食偏全谷，蛋白优先鱼/禽/豆",
                "少红肉、少黄油奶酪甜点、少油炸快餐"
            ),
            whoFits = listOf("关心认知与长期脑健康、能接受均衡而非极端限制的人"),
            risks = listOf("不是治疗或预防痴呆的保证", "肾病等需限钾者不可盲目堆蔬果坚果"),
            howToPractice = listOf(
                "午餐加一大份深绿叶菜", "零食用浆果+坚果替换糕点", "每周安排 1–2 次鱼"
            ),
            evidence = "观察与部分干预研究提示与较慢认知下降相关；因果强度仍在积累，按「健康均衡模式」理解更稳妥。",
            sources = listOf("MIND 饮食原始研究团队公开摘要", "美国心脏协会/阿尔茨海默相关科普综述", "中国居民膳食指南（2022）蔬果全谷原则"),
            related = listOf("mediterranean", "dash", "anti_inflammatory")
        ),
        AdvisorKnowledgeEntry(
            id = "nordic",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "北欧饮食",
            aliases = listOf("北欧饮食", "Nordic diet", "新北欧饮食"),
            summary = "以本地当季蔬果、全谷（如燕麦黑麦）、油菜籽油、鱼类与浆果为主，少加工红肉；与地中海类似，更贴北欧食材。",
            principles = listOf(
                "全谷与根茎类作主食骨架",
                "脂肪多用菜籽油/坚果，常吃鱼",
                "浆果与十字花科蔬菜充足",
                "限制加工肉与含糖饮料"
            ),
            whoFits = listOf("喜欢燕麦黑麦鱼虾、想要结构化均衡模板的人"),
            risks = listOf("照搬北欧食材不必强求；关键是模式不是品牌", "海鲜过敏者需替换蛋白来源"),
            howToPractice = listOf(
                "早餐燕麦+浆果", "用菜籽油或橄榄油炒菜", "红肉周次数下降、鱼或豆替代"
            ),
            evidence = "北欧饮食干预研究对血脂与部分代谢指标有改善报告；证据中等，地域食材可本地化替换。",
            sources = listOf("新北欧饮食公开综述", "北欧营养建议公开摘要", "WHO 健康饮食框架"),
            related = listOf("mediterranean", "dash", "cns_dietary_guidelines_2022")
        ),
        AdvisorKnowledgeEntry(
            id = "low_fodmap",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "低 FODMAP 饮食",
            aliases = listOf("低FODMAP", "FODMAP", "肠易激饮食", "低福德玛普"),
            summary = "短期限制易发酵短链碳水（部分乳糖、果聚糖等）以减轻肠易激相关腹胀腹泻；是阶段性医疗营养工具，不是终身潮流饮食。",
            principles = listOf(
                "严格限制期通常数周，在专业指导下进行",
                "之后系统再引入，找出个人耐受",
                "目标是扩大饮食多样性，不是永久极严"
            ),
            whoFits = listOf("已被评估为肠易激或医生/营养师建议尝试的人"),
            risks = listOf(
                "自行长期严格限制易导致营养单一与焦虑",
                "有报警症状（便血、消瘦、夜间痛等）应先就医，不自行套用"
            ),
            howToPractice = listOf(
                "先就医或找注册营养师，不要只靠网红清单",
                "记录症状与再引入结果",
                "缓解后尽快回到更丰富的日常膳食"
            ),
            evidence = "对部分 IBS 患者短期症状改善有较好证据；必须强调阶段性与专业指导。",
            sources = listOf("Monash 大学低 FODMAP 公开说明", "国际消化病/IBS 饮食管理综述摘要", "中国临床营养相关科普需个体化"),
            related = listOf("cns_dietary_guidelines_2022", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "pregnancy_diet",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "孕期膳食要点",
            aliases = listOf("孕期饮食", "备孕饮食", "怀孕吃什么", "孕期营养"),
            summary = "在均衡膳食基础上增加叶酸、铁、碘、优质蛋白与适量能量；避免生食高危海鲜肉蛋、酒精，补剂方案遵医嘱。",
            principles = listOf(
                "叶酸：备孕至孕早期按医嘱补充",
                "多样蔬果全谷 + 足量优质蛋白与奶豆",
                "注意食安：全熟、少生冷、忌酒精",
                "体重增速个体化，不追求「一人吃两人份」"
            ),
            whoFits = listOf("备孕与孕期需要日常饮食框架的人（医疗决策仍归产科）"),
            risks = listOf("不替代产检与处方补剂", "自行大剂量补维矿可能有害", "生酮等极端模式一般不适合孕期"),
            howToPractice = listOf(
                "每天奶或酸奶 + 深色蔬菜", "肉蛋鱼虾全熟", "咖啡因适量、酒一律不碰"
            ),
            evidence = "孕期营养为指南级共识；具体剂量与检查以产科为准。本条只给膳食框架摘要。",
            sources = listOf("中国居民膳食指南（2022）孕期妇女", "WHO 孕期营养公开建议", "国内产科保健常规宣教"),
            related = listOf("cns_dietary_guidelines_2022", "cns_food_pagoda", "hydration")
        ),
        AdvisorKnowledgeEntry(
            id = "glp1_diet_notes",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "减重药/GLP-1 用药期间饮食注意",
            aliases = listOf("GLP-1", "司美格鲁肽饮食", "减重针吃饭", "GLP1 饮食"),
            summary = "用药期间常见食欲下降与胃肠不适：优先小份、慢吃、足够蛋白与液体，少高脂大餐与酒精；停药后需有饮食计划防反弹。不做用药建议。",
            principles = listOf(
                "蛋白每餐都要有，防瘦体重丢失过多",
                "少油腻、少一次吃太撑，减轻恶心",
                "规律饮水与电解质关注（尤其呕吐腹泻时问医生）",
                "力量训练有助于保肌肉（身体允许时）"
            ),
            whoFits = listOf("已在医生指导下使用相关药物、需要吃饭策略的人"),
            risks = listOf(
                "本 App 不指导是否用药、剂量或停药",
                "持续呕吐、严重腹痛、脱水必须就医",
                "极端少吃可能导致营养不足"
            ),
            howToPractice = listOf(
                "三餐改成更小份但含蛋白", "避开油炸与高糖气泡饮", "与处方医生同步饮食反应"
            ),
            evidence = "胃肠反应与蛋白优先是临床实践中常见管理要点；个体方案必须由处方医生决定。",
            sources = listOf("药品说明书常见不良反应与饮食注意（公开）", "肥胖症诊疗相关营养管理综述摘要", "中国居民膳食指南蛋白与液体原则"),
            related = listOf("high_protein", "habit_building", "hydration")
        ),
        AdvisorKnowledgeEntry(
            id = "flexitarian_detail",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "弹性素食怎么吃够营养",
            aliases = listOf("弹性素食怎么做", "半素", "少肉日", "Meatless Monday"),
            summary = "多数餐以植物为主、偶尔吃肉鱼：关键是用豆制品/蛋奶/海鲜补蛋白与铁锌B12，而不是只吃白米饭炒青菜。",
            principles = listOf(
                "每周设若干「少肉日」，不是永久禁肉也可",
                "每餐植物蛋白：豆腐、豆浆、毛豆、扁豆等",
                "关注铁、锌、钙、B12 与 ω-3",
                "全谷+蔬果保证纤维与微量营养素"
            ),
            whoFits = listOf("想减红肉加工肉、又不愿完全吃素的人"),
            risks = listOf("只减肉不补替代易蛋白与铁不足", "儿童青少年孕妇需更谨慎规划"),
            howToPractice = listOf(
                "肉丝量减半、豆腐量加倍", "每周二三次深海鱼或亚麻籽/核桃", "定期检视是否乏力、再与医生讨论是否查血"
            ),
            evidence = "植物为主的膳食模式与多种健康结局相关；弹性素食依从性通常好于严格素食。",
            sources = listOf("中国居民膳食指南（2022）", "Academy of Nutrition and Dietetics 素食立场摘要", "WHO 植物性饮食相关公开材料"),
            related = listOf("vegetarian_flexitarian", "mediterranean", "cns_food_pagoda")
        ),

        // ── 生活方式（扩展）──────────────────────────────
        AdvisorKnowledgeEntry(
            id = "sedentary_breaks",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "久坐打断",
            aliases = listOf("久坐", "久坐起身", "久坐危害", "站起来活动"),
            summary = "久坐风险不能只靠下班锻炼抵消；白天每隔 30–60 分钟起身走动或拉伸几分钟，对代谢与肌肉骨骼都更友好。",
            principles = listOf(
                "总活动量与「打断久坐」都重要",
                "用闹钟/喝水提醒起身",
                "能站会不长时间连续坐"
            ),
            whoFits = listOf("办公室、开车、刷手机时间很长的人"),
            risks = listOf("已有骨科问题选安全动作", "起立眩晕要慢起并就医评估"),
            howToPractice = listOf(
                "每小时起立走 2–3 分钟", "通话时站着", "午休短散步代替一直刷手机"
            ),
            evidence = "静坐行为与代谢、心血管风险相关的证据较多；打断策略是实用公共卫生建议。",
            sources = listOf("WHO 身体活动与久坐行为指南", "中国居民膳食指南身体活动建议", "CDC 减少静坐科普"),
            related = listOf("exercise", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "screen_sleep",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "屏幕与睡眠",
            aliases = listOf("睡前玩手机", "蓝光", "夜刷", "屏幕影响睡眠"),
            summary = "睡前亮屏与刺激内容会推迟困意、碎片化睡眠；比纠结「蓝光眼镜」更有效的是固定关机时间和卧室暗环境。",
            principles = listOf(
                "睡前 30–60 分钟降刺激、降亮度",
                "卧室尽量暗、凉、安静",
                "床只用来睡觉（少办公少刷剧）"
            ),
            whoFits = listOf("入睡晚、夜醒多、白天靠咖啡硬撑的人"),
            risks = listOf("倒班与睡眠疾病需专科处理", "把严重失眠只归咎于蓝光可能延误就医"),
            howToPractice = listOf(
                "设「夜间模式」闹钟到点充电出卧室", "改用纸书或拉伸", "咖啡因下午之后少碰"
            ),
            evidence = "睡眠卫生建议证据充分；蓝光只是机制之一，行为与节律更关键。",
            sources = listOf("AASM/睡眠卫生公开建议", "CDC 睡眠与屏幕相关科普", "中国睡眠研究会公众教育材料摘要"),
            related = listOf("sleep", "stress", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "social_eating",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "应酬与社交饮食",
            aliases = listOf("应酬吃饭", "聚餐怎么吃", "饭局", "社交饮食"),
            summary = "社交餐不必完美：用「先菜后饭、酒水有数、主食留余地」保住大盘；偶尔放松不等于整天放纵。",
            principles = listOf(
                "先蔬菜与蛋白，主食与酒放后面",
                "酒水提前设上限，或用无糖饮料垫着",
                "第二天回到规律餐，不惩罚式绝食"
            ),
            whoFits = listOf("饭局多、担心应酬打乱节奏的人"),
            risks = listOf("酒精与用药/孕期/肝病冲突时遵医嘱禁酒", "暴食后催吐等行为需专业帮助"),
            howToPractice = listOf(
                "点菜时主动加一份素", "分享甜品只尝几口", "聚餐日仍保留步行回家"
            ),
            evidence = "行为策略与限酒建议来自膳食指南与酒精危害共识；属实践技巧摘要。",
            sources = listOf("中国居民膳食指南（2022）限酒", "WHO 酒精与健康", "CDC 健康饮酒提示"),
            related = listOf("habit_building", "cns_sugar_salt_oil", "meal_rhythm")
        ),
        AdvisorKnowledgeEntry(
            id = "travel_eating",
            kind = AdvisorTopicKind.LIFESTYLE,
            title = "旅行与出差饮食",
            aliases = listOf("出差吃饭", "旅行饮食", "酒店早餐", "在路上怎么吃"),
            summary = "出差旅行追求「别太差」：固定蛋白来源、随身坚果/水果、酒店早餐选蛋奶全谷蔬果，比完美打卡更重要。",
            principles = listOf(
                "每餐有蛋白 + 植物性食物",
                "含糖饮料与油炸当例外",
                "时差日更要规律饮水与固定睡眠窗"
            ),
            whoFits = listOf("经常出差、短途旅行、机场餐饮多的人"),
            risks = listOf("食物过敏在外就餐要会问配料", "水土不服腹泻及时补液并就医"),
            howToPractice = listOf(
                "行李箱放无糖豆浆粉/坚果", "酒店早餐优先蛋、酸奶、水果、燕麦", "晚餐少酱多蒸煮"
            ),
            evidence = "属于膳食指南在特殊场景下的行为落地，证据为实践共识而非单一 RCT。",
            sources = listOf("中国居民膳食指南（2022）", "WHO 旅行健康饮食一般建议", "CDC 旅行者食品安全提示"),
            related = listOf("meal_rhythm", "hydration", "habit_building")
        ),

        // ── 常见问答 FAQ ──────────────────────────────────
        AdvisorKnowledgeEntry(
            id = "faq_breakfast",
            kind = AdvisorTopicKind.FAQ,
            title = "早餐怎么吃",
            aliases = listOf("早餐", "早饭吃什么", "不吃早餐", "早餐搭配"),
            summary = "更好的早餐 = 蛋白 + 全谷/薯类 + 蔬果或奶豆；比「必须吃很多」更重要的是对你可持续、不空腹灌甜饮。",
            principles = listOf(
                "有蛋白（蛋/奶/豆浆/豆腐干）",
                "有慢速碳水（燕麦、全麦、红薯）",
                "少只有油饼+糖豆浆这种高油糖组合天天上"
            ),
            whoFits = listOf("想改善上午状态、或一到中午就暴食的人"),
            risks = listOf("胃病/孕吐等需个体化", "强制塞早餐造成恶心不如改成延后的上午加餐"),
            howToPractice = listOf(
                "鸡蛋+全麦+水果", "豆浆+全麦三明治+蔬菜", "昨天剩菜+一点点主食也行"
            ),
            evidence = "早餐模式与全天能量分配研究结论不完全一致；质量通常比「吃不吃」标签更重要。",
            sources = listOf("中国居民膳食指南（2022）合理进餐", "哈佛公共卫生学院健康早餐科普", "CDC 健康饮食一般建议"),
            related = listOf("meal_rhythm", "cns_food_pagoda", "faq_late_night")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_late_night",
            kind = AdvisorTopicKind.FAQ,
            title = "夜宵怎么办",
            aliases = listOf("夜宵", "宵夜", "晚上饿", "睡前吃东西"),
            summary = "偶发夜宵不致命；问题是高油高盐高糖又靠近睡觉。真饿选蛋白+纤维的小份，并检查是不是晚餐太草率或睡眠不足。",
            principles = listOf(
                "先问：饿，还是渴/无聊/压力",
                "小份酸奶、水果、蛋、豆腐干优于烧烤炸串",
                "夜宵很频繁时，调晚餐与睡眠往往比意志力对抗更有效"
            ),
            whoFits = listOf("夜班、加班晚归、晚餐偏素只吃青菜的人"),
            risks = listOf("胃食管反流睡前大量进食易加重", "糖尿病用药者夜间加餐需遵医嘱"),
            howToPractice = listOf(
                "加班日晚餐留一点主食蛋白", "夜宵清单提前定好", "刷手机时把零食移出视线"
            ),
            evidence = "进餐节律与睡眠卫生相关建议；「绝对不能夜宵」缺乏一刀切证据。",
            sources = listOf("中国居民膳食指南（2022）", "AASM 睡眠卫生", "CDC 健康体重行为建议"),
            related = listOf("meal_rhythm", "sleep", "faq_breakfast")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_meal_replacement",
            kind = AdvisorTopicKind.FAQ,
            title = "代餐能不能长期吃",
            aliases = listOf("代餐", "代餐粉", "代餐奶昔", "全代餐"),
            summary = "代餐适合偶发赶时间或在专业方案里短期用；长期只靠代餐易社交受限、咀嚼与饮食能力退化，且产品参差需看配料与营养标签。",
            principles = listOf(
                "优先看蛋白质、糖、钠与配料是否简单",
                "一天最多替换 1 餐更稳妥（除非医嘱）",
                "其余餐仍吃真正的食物"
            ),
            whoFits = listOf("偶尔来不及做饭、需要可控一餐的人"),
            risks = listOf("疾病期全代餐须医疗监督", "宣传「排毒」「无副作用瘦身」不可信"),
            howToPractice = listOf(
                "选蛋白较高、添加糖低的产品", "搭配一份水果或蔬菜", "周中最多用几天而不是整月"
            ),
            evidence = "代餐在减重试验中可作工具；长期全食物饮食的可持续与社会性通常更好。",
            sources = listOf("肥胖症营养治疗相关综述摘要", "中国居民膳食指南强调食物多样", "GB 28050 便于读标签"),
            related = listOf("faq_takeout", "high_protein", "habit_building")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_takeout",
            kind = AdvisorTopicKind.FAQ,
            title = "外卖怎么点更稳",
            aliases = listOf("外卖", "点外卖", "外卖健康", "外卖少油"),
            summary = "外卖策略：蒸煮拌烤优先、加一份蔬菜、酱料分开、主食可半份；比追求「绝对健康店」更管用。",
            principles = listOf(
                "烹饪方式：蒸/煮/烤/凉拌 > 炸/干锅",
                "主动加蔬菜或菌藻",
                "糖醋、奶油、浓汤酱慎用"
            ),
            whoFits = listOf("一周外卖多次、又没条件家厨的人"),
            risks = listOf("过敏与食安仍取决于商家", "长期高盐外卖对血压不友好"),
            howToPractice = listOf(
                "备注少油少盐酱汁分离", "蛋白质+蔬菜盖饭、米饭减半", "甜饮改无糖茶或白水"
            ),
            evidence = "属于控盐控油控糖在外卖场景的行为落地；证据为指南转化。",
            sources = listOf("中国居民膳食指南（2022）", "WHO 减少钠与游离糖", "地方疾控外卖健康点餐提示摘要"),
            related = listOf("cns_sugar_salt_oil", "faq_milk_tea", "social_eating")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_milk_tea",
            kind = AdvisorTopicKind.FAQ,
            title = "奶茶饮料怎么选",
            aliases = listOf("奶茶", "奶茶热量", "手打饮料", "含糖饮料"),
            summary = "常规奶茶是添加糖与脂肪的密集来源；想喝就当偶尔甜品：少糖/无糖、少小料、小杯，并把当天其他糖源减掉。",
            principles = listOf(
                "糖度尽量低，小料（珍珠布丁奶油）叠加很快",
                "频率比单杯「配方玄学」更关键",
                "用无糖茶、咖啡、奶作日常替代"
            ),
            whoFits = listOf("含糖饮料喝得多、龋齿或控糖需求的人"),
            risks = listOf("无糖不等于无能量（仍可能有乳脂/植脂）", "儿童青少年应更严控"),
            howToPractice = listOf(
                "固定「每周最多几次」", "点三分糖或无糖+少冰", "标签饮料看每 100ml 糖"
            ),
            evidence = "游离糖与含糖饮料的健康风险证据充分；减频是公共卫生核心策略。",
            sources = listOf("WHO 游离糖指南", "中国居民膳食指南（2022）", "CDC 含糖饮料科普"),
            related = listOf("cns_sugar_salt_oil", "faq_takeout", "hydration")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_protein_powder",
            kind = AdvisorTopicKind.FAQ,
            title = "蛋白粉有必要吗",
            aliases = listOf("蛋白粉", "乳清蛋白", "蛋白质粉", "增肌粉"),
            summary = "多数人用食物就能满足蛋白；训练量大、食欲差或素食困难时可把蛋白粉当补剂工具，不能替代训练与整体饮食。",
            principles = listOf(
                "先算食物：肉蛋奶豆是否已经够",
                "补剂选成分单一、来源清楚的产品",
                "总量分配到各餐，不必一次灌很大勺"
            ),
            whoFits = listOf("力量训练者、老年食欲下降、医学上需要口服营养补充者（后者遵医嘱）"),
            risks = listOf("肾病等需限蛋白者禁用盲目增粉", "「增肌粉」常混大量糖与添加剂", "不替代医疗口服营养制剂处方"),
            howToPractice = listOf(
                "训练后一餐食物不够再加一勺", "与牛奶/豆浆拌，不另加糖浆", "优先整食：希腊酸奶、鸡蛋、豆腐"
            ),
            evidence = "蛋白需要量因人而异；食物优先是营养学常规立场，补剂是可选工具。",
            sources = listOf("中国居民膳食指南（2022）", "ISSN 运动营养立场摘要（蛋白）", "FDA/市场监管对膳食补充剂一般提示"),
            related = listOf("high_protein", "exercise", "faq_meal_replacement")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_home_cooking_oil",
            kind = AdvisorTopicKind.FAQ,
            title = "家常菜怎么少油",
            aliases = listOf("少油炒菜", "烹饪用油", "控油炒菜", "油用太多"),
            summary = "家用油超量很常见：改用不粘锅/蒸煮凉拌、油从瓶倒改为勺量、多靠葱姜蒜与酸味提香，比换「神油」更有效。",
            principles = listOf(
                "先减总量，再谈油种",
                "油种可多样：菜籽、橄榄、花生等轮换",
                "复热与油炸次数降下来"
            ),
            whoFits = listOf("觉得菜油大、外食也偏腻、血脂关注者"),
            risks = listOf("过度极低脂可能影响脂溶性维生素吸收与口味依从", "幼儿膳食脂肪需求与成人不同"),
            howToPractice = listOf(
                "每餐用油用勺计量", "蔬菜先焯水再少油翻炒", "一周安排蒸鱼/凉拌黄瓜等零油菜"
            ),
            evidence = "限油与改善油质均为膳食指南要点；行为计量比品牌神话更重要。",
            sources = listOf("中国居民膳食指南（2022）", "中国营养学会烹调油建议", "AHA 膳食脂肪公开建议摘要"),
            related = listOf("cns_sugar_salt_oil", "mediterranean", "faq_takeout")
        ),
        AdvisorKnowledgeEntry(
            id = "faq_salt_blood_pressure",
            kind = AdvisorTopicKind.FAQ,
            title = "血压与盐",
            aliases = listOf("高血压少盐", "吃盐血压", "低钠", "咸菜"),
            summary = "减钠有助于许多血压偏高者；重点砍酱料、腌制、加工食品与餐馆高盐菜，而不只是少捏一点桌盐。",
            principles = listOf(
                "读标签看钠含量",
                "酱油、豆瓣、腌菜、加工肉是隐形盐大户",
                "与富钾食物（若医生未限钾）和体重、运动一起管"
            ),
            whoFits = listOf("血压偏高、有家族史、爱重口的人"),
            risks = listOf("已在服降压药或有肾病者，饮食调整需告知医生", "某些人盐敏感度不同，但公共卫生仍建议限钠"),
            howToPractice = listOf(
                "换淡口酱油并减半用量", "餐馆声明少盐", "用葱姜蒜醋芥末提味"
            ),
            evidence = "减钠降压证据充分；DASH 等模式把限钠与整体膳食结合效果更好。",
            sources = listOf("中国居民膳食指南（2022）", "WHO 钠指南", "DASH 饮食公开说明"),
            related = listOf("dash", "cns_sugar_salt_oil", "faq_takeout")
        ),
        AdvisorKnowledgeEntry(
            id = "glycemic_index_basics",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "升糖指数（GI）是什么",
            aliases = listOf("升糖指数", "GI", "血糖生成指数", "低GI", "高GI"),
            summary = "GI 衡量含 50g 可利用碳水的食物让血糖上升的速度，低 ≤55、中 55–70、高 >70；它是同类食物的比较工具，不是个人血糖预测。",
            principles = listOf(
                "同一种食物因品种、成熟度、加工精细度、烹调时间不同，GI 会差很多（粥熬得越烂越高）",
                "加油、加蛋白会拖慢消化、降低 GI，但热量更高，不等于更健康",
                "低 GI 吃多了血糖照样升，GI 不反映份量和总碳水",
                "混合餐的整体 GI 比单看某一样食物更有意义"
            ),
            whoFits = listOf("想用「同类替换」改善主食结构的人", "血糖偏高、需要更平稳餐后波动的人（配合医嘱）"),
            risks = listOf("GI 不能替代血糖监测，也不能用于诊断", "只看 GI 容易忽略总热量、油盐与膳食整体质量"),
            howToPractice = listOf(
                "主食里掺一部分糙米、燕麦、杂豆",
                "先吃菜和蛋白质，再吃主食",
                "水果吃整果，不榨汁"
            ),
            evidence = "GI 的测定方法与分级有行业标准（WS/T 652—2019、T/CNSS 018—2023）；用于膳食指导时证据不如整体膳食模式充分，宜作辅助参考。",
            sources = listOf(
                "中国营养学会 T/CNSS 018—2023《预包装食品血糖生成指数标示规范》",
                "WS/T 652—2019《食物血糖生成指数测定方法》",
                "中国疾控中心营养与健康所《中国食物成分表（标准版）》GI 附表"
            ),
            related = listOf("glycemic_load", "blood_sugar_diet", "cns_dietary_guidelines_2022")
        ),
        AdvisorKnowledgeEntry(
            id = "glycemic_load",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "份量决定负担：血糖负荷（GL）",
            aliases = listOf("血糖负荷", "GL", "升糖负荷", "吃多少"),
            summary = "GL = GI × 这一份可利用碳水（g）÷ 100；同样是白米饭，吃一碗和吃两碗的 GL 差一倍。常用分档：≤10 低、11–19 中、≥20 高。",
            principles = listOf(
                "GI 描述「速度」，GL 把「份量」算进去，更接近实际影响",
                "主食减半、换粗粮，都能同时降低 GI 与 GL",
                "零食、饮料的 GL 常被低估：一瓶甜饮的糖量可能顶一碗饭"
            ),
            whoFits = listOf("想控制餐后血糖又不想完全戒主食的人", "需要判断「这个能吃多少」而不是「能不能吃」的人"),
            risks = listOf("GL 依赖碳水估算，外食份量只能估，误差会累积", "数字只是参考，不能代替个体血糖反应与医生建议"),
            howToPractice = listOf(
                "先固定主食份量（如每餐一小碗），再谈粗细",
                "高 GI 主食配蔬菜和蛋白质，减少单餐碳水密度",
                "含糖饮料换成水或无糖茶"
            ),
            evidence = "GL 概念在流行病学与临床营养中广泛使用；分档阈值为国际常用口径，个体化仍需结合血糖监测。",
            sources = listOf(
                "中国营养学会 T/CNSS 018—2023 对 GI 标示的相关说明",
                "中国居民膳食指南（2022）主食与添加糖建议",
                "WHO 游离糖摄入建议"
            ),
            related = listOf("glycemic_index_basics", "blood_sugar_diet", "cns_sugar_salt_oil")
        ),
        AdvisorKnowledgeEntry(
            id = "blood_sugar_diet",
            kind = AdvisorTopicKind.GUIDELINE,
            title = "血糖偏高时怎么吃",
            aliases = listOf("血糖高", "糖尿病前期", "控糖饮食", "餐后血糖", "胰岛素抵抗"),
            summary = "重点不是完全戒主食，而是固定份量、粗细搭配、先菜后饭、少甜饮，配合体重与活动管理；已在用药或打胰岛素者必须遵医嘱。",
            principles = listOf(
                "主食定量：每餐一小碗起，优先全谷杂豆，避免粥类单独当一顿",
                "进餐顺序：蔬菜 → 蛋白质 → 主食，餐后血糖通常更平缓",
                "每餐有蛋白质（蛋、鱼、瘦肉、豆制品）和蔬菜",
                "含糖饮料、果汁、甜点是最容易被忽略的快速升糖来源",
                "餐后 10–20 分钟轻活动有助于降低餐后峰值"
            ),
            whoFits = listOf("体检提示空腹血糖偏高、糖化血红蛋白偏高的人", "有糖尿病家族史、腹型肥胖、久坐的人"),
            risks = listOf(
                "本应用不做诊断；出现明显多饮多尿、体重下降应就医",
                "使用降糖药或胰岛素者，饮食调整需与医生/营养师确认，避免低血糖",
                "肾功能异常者的蛋白质与钾摄入需个体化"
            ),
            howToPractice = listOf(
                "先吃半盘菜，再吃肉蛋豆，最后吃主食",
                "把白粥换成杂粮饭或燕麦（不加糖）",
                "甜饮改水、无糖茶；水果放两餐之间、一次一小份"
            ),
            evidence = "进餐顺序、主食质量与体重管理对餐后血糖的影响有随机对照研究支持；具体目标值应遵医嘱。",
            sources = listOf(
                "中国 2 型糖尿病防治指南（公开摘要）",
                "中国居民膳食指南（2022）",
                "WHO 健康饮食与游离糖建议"
            ),
            related = listOf("glycemic_index_basics", "glycemic_load", "dash")
        )
    )
}
