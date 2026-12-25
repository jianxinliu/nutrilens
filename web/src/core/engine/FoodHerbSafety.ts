/* [INPUT]: 仅纯 TypeScript 静态数据与规则（无外部运行时依赖） */
/* [OUTPUT]: 导出 FoodHerbEntry、KitchenSafetyTip、MealSafetyNotice、CondimentSodiumHint、FoodHerbSafety（药食同源检索、家庭食安检索、单餐食材安全提示、调味品一勺折盐换算与 AI 文本格式化） */
/* [POS]: core/engine 的药食同源（国家卫健委食药物质目录）与家庭餐桌食安引擎，服务食安百科页、全局速查、餐食确认页、包装结果页与 AI 本地工具 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

export type FoodHerbGroup = '健脾温和' | '润燥清凉' | '温润理气' | '滋养谷籽'

export interface FoodHerbEntry {
  readonly id: string
  readonly name: string
  readonly aliases: readonly string[]
  readonly group: FoodHerbGroup
  readonly traditionalUse: string
  readonly modernNutrition: string
  readonly tastyWays: string
  readonly caution: string
  readonly source: string
}

export type KitchenSafetyCategory = '采购清洗' | '储存保鲜' | '烹调毒素' | '厨房用油'

export interface KitchenSafetyTip {
  readonly id: string
  readonly title: string
  readonly category: KitchenSafetyCategory
  readonly summary: string
  readonly action: string
  readonly avoid: string
  readonly keywords: readonly string[]
}

export interface MealSafetyNotice {
  readonly id: string
  readonly foodName: string
  readonly title: string
  readonly tip: string
}

export interface CondimentSodiumHint {
  readonly servingLabel: string
  readonly servingGrams: number
  readonly sodiumMgPerServing: number
  readonly saltGramsPerServing: number
  readonly dailySaltPct: number
  readonly headline: string
  readonly tip: string
}

export const FOOD_HERB_GROUPS: readonly FoodHerbGroup[] = [
  '健脾温和',
  '润燥清凉',
  '温润理气',
  '滋养谷籽',
]

export const KITCHEN_SAFETY_CATEGORIES: readonly KitchenSafetyCategory[] = [
  '采购清洗',
  '储存保鲜',
  '烹调毒素',
  '厨房用油',
]

export const FOOD_HERB_ENTRIES: readonly FoodHerbEntry[] = [
  {
    id: 'shanyao',
    name: '山药',
    aliases: ['淮山', '铁棍山药', '山药蛋'],
    group: '健脾温和',
    traditionalUse: '传统常作健脾养胃的温和食材，老少皆宜。',
    modernNutrition: '富含黏液蛋白、钾和抗性淀粉；每 100g 约 57–80 kcal，升糖比白米饭温和，可替代部分精制主食。',
    tastyWays: '清炒山药木耳胡萝卜、排骨/玉米胡萝卜山药炖汤，或蒸熟直接当部分主食。',
    caution: '属于淀粉类薯芋，吃山药时顺手减少几口米饭；削生山药皮易致手痒，建议戴手套。',
    source: '国家卫健委食药物质目录；中国食物成分表',
  },
  {
    id: 'chenpi',
    name: '陈皮',
    aliases: ['橘皮', '广陈皮', '新会陈皮'],
    group: '温润理气',
    traditionalUse: '传统用于理气健脾、解油腻，炖肉煲汤极提香。',
    modernNutrition: '含橙皮苷、柚皮苷等柑橘黄酮与挥发油，自带清香可帮助减少肉菜的用盐和糖色。',
    tastyWays: '炖牛肉/排骨/老鸭放一小片去腥增香；红豆沙、银耳羹或白茶里加一两丝。',
    caution: '日常调味 2–5g 即可；胃酸反流明显者空腹少喝浓陈皮水；防霉防潮避光保存。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'fuling',
    name: '茯苓',
    aliases: ['白茯苓', '云苓', '茯苓粉'],
    group: '健脾温和',
    traditionalUse: '传统常配山药、莲子用于日常清淡食养。',
    modernNutrition: '主要含茯苓多糖与膳食纤维，性味平和、几乎不带额外糖分和热量。',
    tastyWays: '与排骨、玉米、冬瓜同炖汤，或少量入杂粮粥、蒸糕。',
    caution: '日常膳食每次 5–10g 即可，不要把单味食材当药物治病。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'shanzha',
    name: '山楂',
    aliases: ['山楂干', '山里红'],
    group: '温润理气',
    traditionalUse: '酸甜开胃、传统用于吃肉偏腻后的消食解腻。',
    modernNutrition: '富含果胶（可溶性纤维）、有机酸与多酚；炖肉时加几片还能帮助肉质更易软烂。',
    tastyWays: '炖牛腩/红烧肉加 3–4 片干山楂去腻增香；配陈皮苹果煮无糖热果茶。',
    caution: '鲜果或干片有机酸高，胃溃疡、胃酸过多者别空腹大量吃；市售山楂卷/糖葫芦添加糖极高，注意看配料表。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'gouqi',
    name: '枸杞',
    aliases: ['枸杞子', '宁夏枸杞', '黑枸杞'],
    group: '滋养谷籽',
    traditionalUse: '日常煲汤泡水最常见的平补食材。',
    modernNutrition: '富含玉米黄质、β-胡萝卜素（护眼类胡萝卜素）与枸杞多糖；干果含糖量较高。',
    tastyWays: '出锅前 2 分钟撒入丝瓜蛋汤、菌菇汤或蒸蛋，连果一起吃比只泡水吸收更全。',
    caution: '每天一小把（约 10–15g）足够；血糖偏高者控制量；正在服用华法林等抗凝药者避免大量食用并咨询医生。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'baihe',
    name: '百合',
    aliases: ['鲜百合', '兰州百合', '干百合'],
    group: '润燥清凉',
    traditionalUse: '秋冬季常用的润燥清甜食材。',
    modernNutrition: '含膳食纤维、钾与少量植物蛋白；鲜百合清脆微甜，碳水含量高于普通绿叶菜。',
    tastyWays: '西芹炒鲜百合（清脆鲜甜极少盐）、南瓜百合蒸、银耳雪梨百合羹。',
    caution: '鲜百合和莲藕、山药一样含一定淀粉，炖甜羹时少放冰糖。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'shengjiang',
    name: '生姜',
    aliases: ['老姜', '子姜', '嫩姜', '姜丝'],
    group: '温润理气',
    traditionalUse: '中式灶台去腥提香的灵魂，天冷或吃寒凉水产时常搭。',
    modernNutrition: '含姜辣素、姜烯酚，有温和抗炎与缓解轻度恶心晕车作用，几乎零热量。',
    tastyWays: '清蒸鱼铺姜丝、白灼虾配姜葱醋蘸料、炒时蔬爆香炝锅，能大幅减少盐和鸡精用量。',
    caution: '烂姜（发霉腐烂的生姜）含黄樟素等有害物，必须整块丢弃，不能切掉烂处继续吃。',
    source: '国家卫健委食药物质目录；CFSA 科普',
  },
  {
    id: 'yiyiren',
    name: '薏苡仁',
    aliases: ['薏米', '生薏米', '炒薏米', '米仁'],
    group: '健脾温和',
    traditionalUse: '梅雨季、夏季常与赤小豆搭配煮粥煲汤。',
    modernNutrition: '本质是全谷物杂粮，蛋白质和膳食纤维高于精白米，煮前浸泡更易熟烂。',
    tastyWays: '先小火干炒至微黄去生涩味，再和糙米、红豆一起焖杂粮饭，或与冬瓜排骨炖汤。',
    caution: '孕期女性一般不建议大量食用薏苡仁；热量与碳水接近大米，要算在主食额度内。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'lianzi',
    name: '莲子',
    aliases: ['白莲子', '湘莲', '鲜莲子'],
    group: '健脾温和',
    traditionalUse: '温和清香，常入粥羹和汤品。',
    modernNutrition: '富含淀粉、钾、镁与植物蛋白，B 族维生素较白米丰富。',
    tastyWays: '鲜莲子炒虾仁/百合，干莲子配银耳、小米煮杂粮粥。',
    caution: '干莲子碳水较高，算作部分主食；莲子心偏苦，怕苦可去芯；注意防潮防霉。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'hongzao',
    name: '红枣',
    aliases: ['大枣', '灰枣', '骏枣', '枣'],
    group: '滋养谷籽',
    traditionalUse: '天然甜味来源，常用于粥羹与炖汤增甜。',
    modernNutrition: '鲜冬枣维 C 极高；干红枣水分脱除后含糖量高达 60%–70%，铁含量不高且吸收率有限，不是补铁主力。',
    tastyWays: '蒸杂粮饭或煮银耳羹放 2–3 颗借天然甜味，代替额外加白糖/冰糖。',
    caution: '干枣热量与升糖负荷高，日常 2–4 颗即可；血糖偏高者谨慎控制。',
    source: '国家卫健委食药物质目录；中国食物成分表',
  },
  {
    id: 'guiyuan',
    name: '桂圆',
    aliases: ['龙眼肉', '龙眼干', '桂圆干'],
    group: '滋养谷籽',
    traditionalUse: '冬日温甜食材，常用于甜汤与八宝粥。',
    modernNutrition: '干品糖分与热量密集（约 65%+ 碳水），含少量钾和烟酸。',
    tastyWays: '煮醪糟蛋花或银耳汤时放 3–5 颗提天然甘甜，省去白砂糖。',
    caution: '高糖水果干，一次几颗解馋即可，血糖偏高或控重期避免当零食一把一把吃。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'heizhima',
    name: '黑芝麻',
    aliases: ['芝麻', '熟黑芝麻', '黑芝麻酱'],
    group: '滋养谷籽',
    traditionalUse: '传统香醇谷籽食材，增香补钙。',
    modernNutrition: '钙（约 780mg/100g）、铁、锌、维生素 E 与不饱和脂肪酸丰富；热量密度高。',
    tastyWays: '凉拌菠菜、杂粮粥、无糖酸奶或蒸红薯上撒一小勺熟芝麻，瞬间提香。',
    caution: '市售「黑芝麻糊」常排第一的是大米粉和白砂糖，买前看配料表；每日 10g 左右即可，别过量。',
    source: '国家卫健委食药物质目录；中国食物成分表',
  },
  {
    id: 'juhua',
    name: '菊花',
    aliases: ['胎菊', '杭白菊', '贡菊'],
    group: '润燥清凉',
    traditionalUse: '饭后或吃偏腻辛辣后常泡的无糖花茶。',
    modernNutrition: '含黄酮类与绿原酸，几乎零热量，是替代含糖饮料的好选择。',
    tastyWays: '单泡或配 3–5 粒枸杞、一片陈皮热泡，清爽解腻。',
    caution: '菊科植物过敏者避免；偏寒凉，平时容易腹泻胃凉者少喝浓菊花茶。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'juemingzi',
    name: '决明子',
    aliases: ['炒决明子', '草决明'],
    group: '润燥清凉',
    traditionalUse: '传统泡茶用籽，带淡淡烘焙豆香。',
    modernNutrition: '含蒽醌类成分，有轻度润肠作用。',
    tastyWays: '选炒制决明子少量配大麦茶泡饮，香气接近麦茶。',
    caution: '含蒽醌类，不宜长期天天大量泡浓茶（防肠道依赖或黑变风险）；孕期及易腹泻者避免。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'gancao',
    name: '甘草',
    aliases: ['生甘草', '炙甘草', '甘草片'],
    group: '温润理气',
    traditionalUse: '卤料、凉茶、话梅蜜饯中常见的天然甜香配料。',
    modernNutrition: '含甘草酸，甜度远高于蔗糖，卤菜少量增香回甘。',
    tastyWays: '仅作家庭卤味香料中的极少量配角，不建议日常长期泡水喝。',
    caution: '长期或大量摄入甘草酸可能升高血压、导致低血钾，并与地高辛、利尿剂、降压药相互作用；高血压及心血管用药者慎用。',
    source: '国家卫健委食药物质目录；FDA/默沙东药物交互提示',
  },
  {
    id: 'sangshen',
    name: '桑椹',
    aliases: ['桑葚', '黑桑葚', '桑椹干'],
    group: '滋养谷籽',
    traditionalUse: '春末夏初当季浆果，酸甜多汁。',
    modernNutrition: '富含花青素、白藜芦醇、膳食纤维与维生素 C，鲜果热量较低（约 43 kcal/100g）。',
    tastyWays: '鲜果洗净直接拌无糖酸奶，或当两餐间水果小份享用。',
    caution: '鲜果易腐烂，轻柔冲洗现吃；干品糖分浓缩，注意控制份量。',
    source: '国家卫健委食药物质目录；中国食物成分表',
  },
  {
    id: 'luohanguo',
    name: '罗汉果',
    aliases: ['罗汉果干'],
    group: '润燥清凉',
    traditionalUse: '咽干喉燥时常泡的甘甜草本果。',
    modernNutrition: '甜味来自罗汉果甜苷，几乎不升血糖、零热量，可作控糖期的天然甜味调味。',
    tastyWays: '掰 1/4 个泡一壶温水，或炖雪梨银耳羹时替代冰糖。',
    caution: '一次用 1/4–1/3 个即可，太浓偏甜易腻；脾胃虚寒易腹泻者别喝冰凉浓茶。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'yuzhu',
    name: '玉竹',
    aliases: ['湘玉竹'],
    group: '润燥清凉',
    traditionalUse: '广式/江南秋燥煲汤常用清甜食材。',
    modernNutrition: '含玉竹多糖与膳食纤维，味清甘不腻，能为清汤增加自然甜润感。',
    tastyWays: '沙参玉竹老鸭汤、玉竹百合瘦肉汤，少放盐靠食材本味出鲜。',
    caution: '日常煲汤放 10g 左右即可，喝汤同时吃汤里的瘦肉和蔬菜，不要只喝浓油汤。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'gegen',
    name: '葛根',
    aliases: ['粉葛', '葛根粉'],
    group: '健脾温和',
    traditionalUse: '岭南常用粉葛煲汤，清爽甘甜。',
    modernNutrition: '含葛根素等异黄酮及大量淀粉；鲜粉葛煲汤清甜解腻，纯葛根粉属高碳水淀粉。',
    tastyWays: '粉葛鲮鱼/排骨胡萝卜汤，粉葛可替代一部分米饭。',
    caution: '冲调葛根粉升糖较快，血糖偏高者控制份量并配蛋白/坚果同吃，别额外加大量糖。',
    source: '国家卫健委食药物质目录',
  },
  {
    id: 'bohe',
    name: '薄荷',
    aliases: ['鲜薄荷', '薄荷叶'],
    group: '润燥清凉',
    traditionalUse: '夏日清凉提神香草，云南/东南常直接入菜。',
    modernNutrition: '含薄荷醇与挥发油，零热量提香，能替代重油重盐调味。',
    tastyWays: '薄荷拌牛肉、柠檬薄荷冰水、青瓜薄荷凉拌菜，清爽解腻。',
    caution: '胃食管反流人群喝浓薄荷茶可能放松贲门加重反酸，少量点缀即可。',
    source: '国家卫健委食药物质目录',
  },
]

export const KITCHEN_SAFETY_TIPS: readonly KitchenSafetyTip[] = [
  {
    id: 'wash_pesticide',
    title: '蔬果清洗去农残：流动水 + 焯水最靠谱',
    category: '采购清洗',
    summary: '水溶性农残靠流动清水冲洗，脂溶性或缝隙残留靠轻搓和短时焯水。',
    action: '先用流动清水冲洗并轻搓 30 秒以上再切（不要切碎后久泡）；菠菜、西兰花、四季豆等可沸水焯 30–60 秒，既去农残又降草酸。',
    avoid: '不必迷信昂贵洗菜机；不要用洗洁精长时间浸泡切开的蔬菜。',
    keywords: ['洗菜', '农残', '蔬菜', '清洗', '草酸', '西兰花', '菠菜', '水果'],
  },
  {
    id: 'leftover_2h',
    title: '剩菜保存「2 小时红线」与彻底复热',
    category: '储存保鲜',
    summary: '室温 4–60℃ 是细菌快速繁殖的危险温区，等菜彻底凉透才放冰箱反而更易变质。',
    action: '做多了在动筷子前就分装进保鲜盒，温热不烫手（室温 ≤2 小时、夏天 ≤1 小时）立刻密封冷藏（≤4℃）；吃前彻底加热至沸腾（中心 ≥75℃）。',
    avoid: '绿叶蔬菜尽量当顿吃完不隔夜；同一份剩菜不要反复复热超过 1 次。',
    keywords: ['剩菜', '隔夜菜', '冰箱', '保存', '复热', '带饭', '亚硝酸盐'],
  },
  {
    id: 'cross_contamination',
    title: '生熟分开与冰箱上下分区',
    category: '储存保鲜',
    summary: '家庭食物中毒最常见的原因是生肉海鲜汁水污染了直接入口的熟食或水果。',
    action: '准备两块砧板/两把刀分开处理生肉与熟食凉拌菜；冰箱里熟食、水果放上层，生肉水产装密封盒放最下层。',
    avoid: '切完生鸡肉/海鲜只用水冲一下砧板就切黄瓜、卤味或水果。',
    keywords: ['生熟分开', '砧板', '冰箱', '生肉', '海鲜', '凉拌', '沙门氏菌'],
  },
  {
    id: 'aflatoxin_mold',
    title: '发苦坚果、发霉粮油与腐烂生姜直接丢弃',
    category: '采购清洗',
    summary: '发霉花生、玉米、坚果中的黄曲霉素极耐高温（280℃ 才裂解），煮沸炒熟都去不掉。',
    action: '坚果买小包装、开封密封冷藏防潮；吃到发苦的花生/瓜子/核桃立刻吐掉漱口；生姜、水果局部发霉整块丢弃。',
    avoid: '舍不得扔而把发霉部分切掉继续吃，或把受潮发霉的花生炒熟吃。',
    keywords: ['发霉', '坚果', '花生', '黄曲霉', '烂姜', '生姜', '谷物', '大米'],
  },
  {
    id: 'wood_ear_soak',
    title: '干木耳、银耳冷水短泡，绝不隔夜久泡',
    category: '烹调毒素',
    summary: '高温潮湿环境下长时间泡发木耳/银耳或湿米粉，可能滋生椰毒假单胞菌并产生致命的米酵菌酸（耐高温）。',
    action: '吃多少泡多少，用干净冷水泡发 1–3 小时（不超过 4 小时），天热放冰箱冷藏泡发；换水洗净后充分煮熟。',
    avoid: '头天晚上常温泡木耳第二天吃；摸起来发黏、有异味的泡发木耳或湿河粉立刻丢弃。',
    keywords: ['木耳', '黑木耳', '银耳', '米酵菌酸', '泡发', '河粉', '湿米粉'],
  },
  {
    id: 'green_beans_cook',
    title: '四季豆、扁豆、油豆角必须彻底烧熟焖透',
    category: '烹调毒素',
    summary: '未熟透的四季豆/扁豆含皂苷和植物血球凝集素，容易引发恶心、呕吐、腹痛。',
    action: '两头撕筋后先沸水焯 3–5 分钟，再充分翻炒焖透至豆荚失去生绿色、嚼着无豆腥生硬感。',
    avoid: '追求「脆嫩翠绿」只大火快炒两分钟，或凉拌未彻底煮透的豆角。',
    keywords: ['四季豆', '扁豆', '豆角', '油豆角', '芸豆', '皂苷', '熟透'],
  },
  {
    id: 'potato_lily',
    title: '发芽发绿土豆与鲜黄花菜避坑',
    category: '烹调毒素',
    summary: '发绿发芽的土豆龙葵碱剧增；鲜黄花菜含类秋水仙碱物质，生吃或未焯水易引起肠胃中毒。',
    action: '土豆避光阴凉存放，大面积发芽或表皮变绿直接丢弃；鲜黄花菜务必先去花蕊、沸水焯烫再冷水浸泡 2 小时后彻底炒熟（或直接买干黄花菜）。',
    avoid: '把发绿土豆简单削皮继续吃；鲜黄花菜直接下火锅涮几秒就吃。',
    keywords: ['土豆', '马铃薯', '发芽', '龙葵碱', '黄花菜', '鲜黄花菜'],
  },
  {
    id: 'seafood_cook',
    title: '淡水鱼虾贝类彻底熟透，远离生腌醉蟹',
    category: '烹调毒素',
    summary: '白酒、醋、芥末、蒜泥都杀不死淡水鱼虾蟹里的肝吸虫、肺吸虫或致病弧菌。',
    action: '鱼虾贝类中心熟透（虾变红卷曲、贝类完全开口后继续煮 1–2 分钟）；孕妇、老人、儿童避免生食鱼生、溏心蛋与未经巴氏杀菌的生奶。',
    avoid: '迷信「高度白酒+芥末能杀菌」而吃生腌淡水鱼虾或醉蟹。',
    keywords: ['生腌', '醉蟹', '鱼生', '刺身', '海鲜', '淡水鱼', '寄生虫', '贝类'],
  },
  {
    id: 'oil_smoke_rotation',
    title: '厨房常备 2 种油轮换，热锅凉油不冒烟',
    category: '厨房用油',
    summary: '油温冒浓烟会加速油脂氧化产生有害物，且全年只吃一种油容易脂肪酸比例失衡。',
    action: '高温快炒用低芥酸菜籽油/山茶油/花生油/稻米油；凉拌或出锅淋香用亚麻籽油/紫苏油/核桃油/特级初榨橄榄油；买小瓶避光远离灶台存放。',
    avoid: '把亚麻籽油/初榨橄榄油烧冒烟爆炒；反复使用油炸剩油。',
    keywords: ['食用油', '油烟', '炒菜油', '凉拌油', '菜籽油', '花生油', '橄榄油', '亚麻籽油', '紫苏油'],
  },
  {
    id: 'hidden_sodium_kitchen',
    title: '中式厨房隐形钠：复合调料别和盐叠加',
    category: '厨房用油',
    summary: '1 瓷勺普通生抽（15ml）约含 2.2–2.6g 盐，已经接近全天建议盐上限（5g）的一半。',
    action: '菜里放了生抽、蚝油、豆瓣酱、腐乳、鸡精就同步减盐；出锅前再撒盐，用番茄、香菇、葱姜蒜、陈醋提鲜，减盐依然下饭。',
    avoid: '一边倒两勺生抽蚝油、一边按老习惯加一勺盐，再喝掉整碗咸菜汤。',
    keywords: ['隐形钠', '酱油', '生抽', '蚝油', '豆瓣酱', '盐', '减盐', '控钠'],
  },
]

const MEAL_SAFETY_RULES: ReadonlyArray<{
  id: string
  keywords: readonly string[]
  title: string
  tip: string
}> = [
  {
    id: 'ms_green_bean',
    keywords: ['四季豆', '扁豆', '油豆角', '芸豆'],
    title: '豆角务必彻底熟透',
    tip: '四季豆/扁豆未焖透易引起肠胃不适，确认已失去生绿色且无豆腥硬感。',
  },
  {
    id: 'ms_wood_ear',
    keywords: ['木耳', '黑木耳', '银耳'],
    title: '泡发木耳/银耳别隔夜',
    tip: '干木耳/银耳建议冷水短时现泡（≤4 小时）并充分煮熟，发黏有异味立刻丢弃。',
  },
  {
    id: 'ms_daylily',
    keywords: ['鲜黄花菜', '黄花菜'],
    title: '鲜黄花菜需先焯泡',
    tip: '鲜黄花菜食用前需去蕊、沸水焯透并浸泡后再炒熟；干黄花菜则较安全。',
  },
  {
    id: 'ms_raw_seafood',
    keywords: ['生腌', '醉蟹', '醉虾', '淡水鱼生', '顺德鱼生'],
    title: '生腌/淡水鱼生留意寄生虫风险',
    tip: '酒醋芥末无法彻底杀灭寄生虫与致病菌，建议偶尝且孕妇/老人/儿童避免。',
  },
  {
    id: 'ms_ginkgo',
    keywords: ['白果', '银杏果'],
    title: '白果去芯熟吃且严格限量',
    tip: '白果含微量银杏毒素，须去绿胚芯彻底熟透，成人单次不超过 10 颗、儿童慎食。',
  },
]

const CONDIMENT_KEYWORDS: ReadonlyArray<{ keyword: string; servingLabel: string; servingGrams: number }> = [
  { keyword: '生抽', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '老抽', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '酱油', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '蚝油', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '豆瓣酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '黄豆酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '甜面酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '拌饭酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '辣椒酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '芝麻酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '沙拉酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '番茄酱', servingLabel: '1 瓷勺（约 15g）', servingGrams: 15 },
  { keyword: '腐乳', servingLabel: '1 小块（约 15g）', servingGrams: 15 },
  { keyword: '鸡精', servingLabel: '1 小勺（约 5g）', servingGrams: 5 },
  { keyword: '味精', servingLabel: '1 小勺（约 5g）', servingGrams: 5 },
  { keyword: '火锅底料', servingLabel: '1 人份（约 35g）', servingGrams: 35 },
  { keyword: '榨菜', servingLabel: '半小袋（约 35g）', servingGrams: 35 },
]

export const FoodHerbSafety = {
  herbs(): readonly FoodHerbEntry[] {
    return FOOD_HERB_ENTRIES
  },

  safetyTips(): readonly KitchenSafetyTip[] {
    return KITCHEN_SAFETY_TIPS
  },

  searchHerbs(query: string, group?: FoodHerbGroup | null): FoodHerbEntry[] {
    const q = query.trim().toLowerCase()
    return FOOD_HERB_ENTRIES.filter((entry) => {
      if (group && entry.group !== group) return false
      if (q === '') return true
      return (
        entry.name.toLowerCase().includes(q) ||
        entry.aliases.some((a) => a.toLowerCase().includes(q)) ||
        entry.traditionalUse.toLowerCase().includes(q) ||
        entry.modernNutrition.toLowerCase().includes(q) ||
        entry.tastyWays.toLowerCase().includes(q)
      )
    })
  },

  searchSafety(query: string, category?: KitchenSafetyCategory | null): KitchenSafetyTip[] {
    const q = query.trim().toLowerCase()
    return KITCHEN_SAFETY_TIPS.filter((tip) => {
      if (category && tip.category !== category) return false
      if (q === '') return true
      return (
        tip.title.toLowerCase().includes(q) ||
        tip.summary.toLowerCase().includes(q) ||
        tip.action.toLowerCase().includes(q) ||
        tip.keywords.some((k) => k.toLowerCase().includes(q))
      )
    })
  },

  /** 为 AI 工具提供联合检索文本（先查药食同源，再查家庭食安）。 */
  lookupForAgent(query: string): string {
    const q = query.trim()
    if (q === '') {
      return `本地收录 ${FOOD_HERB_ENTRIES.length} 种常见食药物质（${FOOD_HERB_ENTRIES.slice(0, 8).map((e) => e.name).join('、')}等）及 ${KITCHEN_SAFETY_TIPS.length} 条家庭食安红线（农残清洗、剩菜2小时冷藏、木耳泡发、四季豆熟透、厨房用油轮换、隐形钠等）。请提供具体食材或食安关键词。`
    }
    const herbs = this.searchHerbs(q).slice(0, 3)
    const tips = this.searchSafety(q).slice(0, 3)
    if (herbs.length === 0 && tips.length === 0) {
      return `本地药食同源与家庭食安库未找到「${q}」。可换更常见的食材名，或用权威机构站点进一步核对。`
    }
    const blocks: string[] = []
    for (const h of herbs) {
      blocks.push(
        `【食药物质 · ${h.name}（${h.group}）】\n` +
          `传统定位：${h.traditionalUse}\n` +
          `现代营养：${h.modernNutrition}\n` +
          `入菜吃法：${h.tastyWays}\n` +
          `注意与禁忌：${h.caution}\n` +
          `出处：${h.source}`,
      )
    }
    for (const t of tips) {
      blocks.push(
        `【家庭食安 · ${t.title}（${t.category}）】\n` +
          `要点：${t.summary}\n` +
          `怎么做：${t.action}\n` +
          `避坑：${t.avoid}`,
      )
    }
    return blocks.join('\n\n')
  },

  /** 餐食确认页/详情页的食材烹调安全提醒（纯本地，宁可少报不乱惊吓）。 */
  checkMealSafety(foodNames: readonly string[]): MealSafetyNotice[] {
    const seen = new Set<string>()
    const out: MealSafetyNotice[] = []
    for (const raw of foodNames) {
      const name = raw.trim()
      if (name === '') continue
      for (const rule of MEAL_SAFETY_RULES) {
        if (seen.has(rule.id)) continue
        if (rule.keywords.some((kw) => name.includes(kw))) {
          seen.add(rule.id)
          out.push({
            id: rule.id,
            foodName: name,
            title: rule.title,
            tip: rule.tip,
          })
        }
      }
    }
    return out
  },

  /**
   * 对调味品包装的钠含量做「一勺≈几克盐」生活化换算。
   * 按中国膳食指南成人每日盐上限 5g（约 2000mg 钠）计算；非调味品或钠过低返回 null。
   */
  condimentSodiumHint(productName: string | null | undefined, sodiumMgPer100g: number | null | undefined): CondimentSodiumHint | null {
    const name = (productName ?? '').trim()
    if (name === '' || sodiumMgPer100g === null || sodiumMgPer100g === undefined || !Number.isFinite(sodiumMgPer100g) || sodiumMgPer100g < 800) {
      return null
    }
    const matched = CONDIMENT_KEYWORDS.find((c) => name.includes(c.keyword))
    if (!matched) return null
    const sodiumMgPerServing = Math.round((sodiumMgPer100g * matched.servingGrams) / 100)
    const saltGramsPerServing = Number((sodiumMgPerServing / 400).toFixed(1))
    const dailySaltPct = Math.round((sodiumMgPerServing / 2000) * 100)
    return {
      servingLabel: matched.servingLabel,
      servingGrams: matched.servingGrams,
      sodiumMgPerServing,
      saltGramsPerServing,
      dailySaltPct,
      headline: `厨房隐形钠换算：${matched.servingLabel}约等于 ${saltGramsPerServing}g 盐（约占全天上限 ${dailySaltPct}%）`,
      tip:
        dailySaltPct >= 35
          ? '这款属于高钠复合调料，做菜用了它就别再额外放盐；起锅前点入，配合葱姜蒜/番茄/香醋提鲜更省盐。'
          : '用它调味时同步减少食盐用量，避免一桌菜隐形钠叠加。',
    }
  },
}
