/* [INPUT]: 依赖 ./GlycemicIndex（GlycemicIndex、GlycemicGrade、GlycemicFood），按本地月份计算当季状态与 GI 关联 */
/* [OUTPUT]: 导出 SeasonKey、VegetableCategory、SeasonalVegetable、ResolvedVegGlycemic、SeasonalVegetables（当季筛选、饮食页推荐、搜索、月份格式化与 GI 解析） */
/* [POS]: core/engine 的当季蔬菜知识库引擎，服务「饮食页当季推荐卡」「当季蔬菜百科查询页」与全局速查，并直接关联本地升糖指数库 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/engine/CLAUDE.md */

import { GlycemicGrade, GlycemicIndex, type GlycemicFood } from './GlycemicIndex'

export type SeasonKey = 'spring' | 'summer' | 'autumn' | 'winter'

export interface SeasonSpec {
  readonly key: SeasonKey
  readonly label: string
  readonly shortLabel: string
  readonly months: readonly number[]
  readonly summary: string
}

export const SEASONS: readonly SeasonSpec[] = [
  {
    key: 'spring',
    label: '春季（3–5月）',
    shortLabel: '春季',
    months: [3, 4, 5],
    summary: '春芽嫩茎与绿叶菜集中上市，鲜嫩清香、叶酸与维 C 充足。',
  },
  {
    key: 'summer',
    label: '夏季（6–8月）',
    shortLabel: '夏季',
    months: [6, 7, 8],
    summary: '瓜茄类、豆荚与耐热绿叶菜正当时，水分和钾丰富，清爽解暑。',
  },
  {
    key: 'autumn',
    label: '秋季（9–11月）',
    shortLabel: '秋季',
    months: [9, 10, 11],
    summary: '根茎薯芋、南瓜与莲藕丰收，口感绵甜；注意淀粉类蔬菜要算进主食。',
  },
  {
    key: 'winter',
    label: '冬季（12–2月）',
    shortLabel: '冬季',
    months: [12, 1, 2],
    summary: '霜打叶菜、萝卜、白菜、十字花科与冬笋最甜嫩，温和耐存不易踩反季坑。',
  },
]

export type VegetableCategory =
  | '深色绿叶'
  | '十字花科'
  | '瓜茄类'
  | '根茎薯芋'
  | '豆荚嫩茎'
  | '菌菇类'

export const VEGETABLE_CATEGORIES: readonly VegetableCategory[] = [
  '深色绿叶',
  '十字花科',
  '瓜茄类',
  '根茎薯芋',
  '豆荚嫩茎',
  '菌菇类',
]

export type SeasonStatus = 'peak' | 'in_season' | 'off_season'

export interface SeasonalVegetable {
  readonly id: string
  readonly name: string
  readonly aliases: readonly string[]
  readonly category: VegetableCategory
  /** 自然露地/应季上市月份（1–12）。 */
  readonly months: readonly number[]
  /** 口感与营养最巅峰的核心月份（1–12）。 */
  readonly peakMonths: readonly number[]
  /** 是否属于淀粉/碳水偏高蔬菜（吃它时建议减少部分米面）。 */
  readonly isStarchy: boolean
  /** 一句话营养亮点，供卡片列表直出。 */
  readonly nutritionSummary: string
  /** 2–4 个核心营养关键词。 */
  readonly keyNutrients: readonly string[]
  /** 当季吃为什么更舒服 / 反季常见口感差异。 */
  readonly seasonalNote: string
  /** 简单好抄的挑菜或烹调建议。 */
  readonly cookingTip: string
  /** 可选食用提醒（草酸、必熟透、淀粉扣主食等）。 */
  readonly caution?: string
  /** 关联到 GlycemicIndex 内置实测条目 id；未单独入表的非淀粉蔬菜为 null。 */
  readonly glycemicId: string | null
  /** 参考 GI 数值（优先取 glycemicId 对应表项的实测值，未入表的非淀粉菜按参考值展示）。 */
  readonly giRef: number
  /** 针对本蔬菜的升糖解释（非淀粉菜说明极低负荷，淀粉菜提醒替代主食）。 */
  readonly giNote: string
}

export interface ResolvedVegGlycemic {
  readonly gi: number
  readonly grade: GlycemicGrade
  readonly food: GlycemicFood | null
  /** 跳转到升糖指数页时预填的搜索词（直连表项填 food.name，未单独入表的非淀粉菜填「蔬菜」）。 */
  readonly queryText: string
  /** 关联的 GI 表项名称；未单独入表的非淀粉蔬菜为 null。 */
  readonly matchedName: string | null
  /** 是否直接对应本菜实测 GI 条目（而非同类参考）。 */
  readonly isDirectMatch: boolean
  readonly note: string
}

export interface FoodNameSample {
  readonly name: string
  readonly category?: string
}

export interface VegRecommendOptions {
  now?: number
  /** 可选：直接传 1–12 月份，避免调用方因分钟级 now 刷新触发重算。 */
  month?: number
  /** 今日已吃过的食物名列表，推荐时尽量避开重复。 */
  eatenNames?: Iterable<string>
  /** 今日蔬果偏少时更偏重深色绿叶与十字花科。 */
  needDarkVeg?: boolean
  /** 低碳/生酮模式时避免推荐淀粉类蔬菜。 */
  isLowCarb?: boolean
  limit?: number
}

export interface VegSearchFilter {
  season?: SeasonKey | 'now' | 'off_season' | 'all'
  category?: VegetableCategory | 'all'
  giGrade?: string | null
  now?: number
  month?: number
}

const ENTRIES: readonly SeasonalVegetable[] = [
  // ── 冬季核心（12–2 月） ────────────────────────────────────
  {
    id: 'spinach',
    name: '菠菜',
    aliases: ['霜打菠菜', '波斯菜', '红根菠菜'],
    category: '深色绿叶',
    months: [10, 11, 12, 1, 2, 3, 4],
    peakMonths: [11, 12, 1, 2, 3],
    isStarchy: false,
    nutritionSummary: '叶酸、维生素 K、β-胡萝卜素与钾含量突出，深色绿叶代表。',
    keyNutrients: ['叶酸', '维K', 'β-胡萝卜素', '钾'],
    seasonalNote: '秋冬霜打后淀粉转化为可溶性糖，叶片厚实回甘、涩味轻；盛夏反季大棚菠菜易发苦发柴。',
    cookingTip: '沸水焯 30 秒再清炒或做蛋汤，既去大部分草酸，口感也更软嫩。',
    caution: '草酸偏高，肾结石易发人群务必先焯水再吃。',
    glycemicId: 'spinach',
    giRef: 15,
    giNote: 'GI 约 15，碳水极低，餐前先吃有助平缓整餐血糖曲线。',
  },
  {
    id: 'napa_cabbage',
    name: '大白菜',
    aliases: ['白菜', '黄芽白', '结球白菜'],
    category: '十字花科',
    months: [10, 11, 12, 1, 2, 3],
    peakMonths: [11, 12, 1, 2],
    isStarchy: false,
    nutritionSummary: '水分足、热量极低，提供维生素 C、膳食纤维与十字花科硫苷，温和不刺激肠胃。',
    keyNutrients: ['维C', '膳食纤维', '低热量', '钾'],
    seasonalNote: '冬日低温贮存后菜帮脆甜多汁，最适合肠胃敏感或吃反季菜不舒服时打底。',
    cookingTip: '菜帮切斜片快炒或配豆腐炖汤，清甜暖胃又好消化。',
    glycemicId: null,
    giRef: 20,
    giNote: 'GI 约 20，属于极低升糖负荷蔬菜，减脂和控糖期可放心多吃。',
  },
  {
    id: 'white_radish',
    name: '白萝卜',
    aliases: ['萝卜', '青萝卜', '水萝卜'],
    category: '十字花科',
    months: [10, 11, 12, 1, 2, 3],
    peakMonths: [11, 12, 1, 2],
    isStarchy: false,
    nutritionSummary: '富含维生素 C、钾与芥子油苷，水分超 90%，解腻助消化。',
    keyNutrients: ['维C', '钾', '低热量', '十字花科'],
    seasonalNote: '「冬吃萝卜夏吃姜」，冬季白萝卜紧实清甜不糠心；夏季反季萝卜易辛辣发空。',
    cookingTip: '挑掂着沉手、表皮光滑的；炖排骨、牛腩或切丝清炖汤都很温和。',
    glycemicId: null,
    giRef: 26,
    giNote: 'GI 约 26，虽属根茎但淀粉很少，炖煮后也不易引起血糖明显波动。',
  },
  {
    id: 'choy_sum_red',
    name: '红菜薹',
    aliases: ['菜薹', '紫菜薹', '菜心', '广东菜心'],
    category: '深色绿叶',
    months: [11, 12, 1, 2, 3],
    peakMonths: [12, 1, 2],
    isStarchy: false,
    nutritionSummary: '紫红茎叶富含花青素、维生素 C、钙与叶酸，深色菜中的冬季宝藏。',
    keyNutrients: ['花青素', '维C', '钙', '叶酸'],
    seasonalNote: '经过低温打霜的菜薹脆嫩清甜无渣，是南方冬季最鲜的时令菜之一。',
    cookingTip: '掐去老根，热锅少油蒜蓉快炒或白灼，保留爽脆与花青素。',
    glycemicId: null,
    giRef: 15,
    giNote: '叶菜类参考 GI 约 15，几乎不含淀粉，控糖非常友好。',
  },
  {
    id: 'pea_shoots',
    name: '豌豆尖',
    aliases: ['豌豆苗', '豆苗', '龙须菜'],
    category: '深色绿叶',
    months: [11, 12, 1, 2, 3, 4],
    peakMonths: [12, 1, 2, 3],
    isStarchy: false,
    nutritionSummary: '嫩芽叶酸、维生素 C、β-胡萝卜素与植物蛋白比例在叶菜中都很亮眼。',
    keyNutrients: ['叶酸', '维C', 'β-胡萝卜素', '高嫩度纤维'],
    seasonalNote: '冬春冷凉气候下生长才足够柔嫩清香，天一热就容易发老带苦。',
    cookingTip: '清汤滚 10 秒即出锅，或蒜蓉大火快炒，久煮会失去清甜。',
    glycemicId: null,
    giRef: 15,
    giNote: '嫩叶类参考 GI 约 15，碳水极低、升糖负担微乎其微。',
  },
  {
    id: 'winter_bamboo_shoot',
    name: '冬笋',
    aliases: ['毛笋', '竹笋'],
    category: '豆荚嫩茎',
    months: [11, 12, 1, 2],
    peakMonths: [12, 1],
    isStarchy: false,
    nutritionSummary: '高膳食纤维、高钾、低脂肪低热量，鲜味氨基酸丰富，增饱腹感。',
    keyNutrients: ['膳食纤维', '钾', '低脂', '鲜味氨基酸'],
    seasonalNote: '未出土的冬季嫩笋肉质致密鲜甜，错季基本只有水煮罐头或老笋。',
    cookingTip: '切薄片冷水下锅加少许盐焯水 3–5 分钟去涩去草酸，再炒肉片或炖汤。',
    caution: '粗纤维多且含草酸，胃肠偏弱者一次别吃太多，务必先焯水。',
    glycemicId: null,
    giRef: 15,
    giNote: '竹笋参考 GI 约 15，高纤维几乎不升糖。',
  },
  {
    id: 'broccoli',
    name: '西兰花',
    aliases: ['绿花菜', '青花菜', '花椰菜', '花菜', '松花菜'],
    category: '十字花科',
    months: [10, 11, 12, 1, 2, 3, 4],
    peakMonths: [11, 12, 1, 2, 3],
    isStarchy: false,
    nutritionSummary: '维生素 C、叶酸、维生素 K 与萝卜硫素前体含量俱佳，营养密度极高。',
    keyNutrients: ['维C', '萝卜硫素', '叶酸', '维K'],
    seasonalNote: '冷凉季节花球紧密鲜甜，虫害少、用药少，比盛夏反季花球更紧实耐吃。',
    cookingTip: '小朵焯水 1 分钟或隔水蒸 3–5 分钟最保留萝卜硫素与维 C，别炖烂。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，高纤维低淀粉，非常适合减脂与稳血糖餐盘。',
  },
  {
    id: 'garland_chrysanthemum',
    name: '茼蒿',
    aliases: ['蓬蒿', '皇帝菜', '蒿子杆'],
    category: '深色绿叶',
    months: [10, 11, 12, 1, 2, 3, 4],
    peakMonths: [11, 12, 1, 2],
    isStarchy: false,
    nutritionSummary: '富含胡萝卜素、钾、钙与芳香挥发油，有助于增进食欲、丰富餐桌风味。',
    keyNutrients: ['胡萝卜素', '钾', '钙', '芳香醇'],
    seasonalNote: '秋冬气温低时香气柔和、茎叶鲜脆；高温季容易抽薹变老发苦。',
    cookingTip: '急火清炒、涮锅或蒸粉茼蒿都很出彩，避免长时间焖煮。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，碳水极低，可作为餐前垫底蔬菜。',
  },
  {
    id: 'baby_bok_choy_er',
    name: '儿菜',
    aliases: ['抱子芥', '娃娃芥菜', '超生菜'],
    category: '十字花科',
    months: [12, 1, 2, 3],
    peakMonths: [12, 1, 2],
    isStarchy: false,
    nutritionSummary: '芥菜类嫩芽，维生素 C、钙和膳食纤维突出，入口清脆微甜带一丝清香。',
    keyNutrients: ['维C', '钙', '膳食纤维', '十字花科'],
    seasonalNote: '纯正冬春时令菜，仅在冷凉季节上市，几乎没有反季大棚货，吃着踏实。',
    cookingTip: '切片白灼蘸料、清炒或煮清汤都很鲜甜，切薄片更易入味。',
    glycemicId: null,
    giRef: 15,
    giNote: '十字花科参考 GI 约 15，碳水含量极低。',
  },
  {
    id: 'kailan',
    name: '芥蓝',
    aliases: ['白花芥蓝', '格蓝菜'],
    category: '十字花科',
    months: [11, 12, 1, 2, 3, 4],
    peakMonths: [12, 1, 2, 3],
    isStarchy: false,
    nutritionSummary: '钙、维生素 C、β-胡萝卜素与硫苷含量在绿叶菜中名列前茅，草酸却远低于菠菜。',
    keyNutrients: ['高钙低草酸', '维C', 'β-胡萝卜素', '叶酸'],
    seasonalNote: '冬春低温期菜苔肥嫩甘甜，补钙吸收率高；天热时纤维粗糙易发苦。',
    cookingTip: '削去粗茎外皮，白灼淋少许生抽或姜汁快炒，脆爽解腻。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，低糖低卡且高饱腹。',
  },
  {
    id: 'baby_cabbage',
    name: '娃娃菜',
    aliases: ['迷你白菜', '高山娃娃菜'],
    category: '十字花科',
    months: [10, 11, 12, 1, 2, 3, 4],
    peakMonths: [11, 12, 1, 2],
    isStarchy: false,
    nutritionSummary: '富含钾、叶酸与维生素 C，叶片细嫩、膳食纤维柔和，对胃非常友好。',
    keyNutrients: ['钾', '叶酸', '维C', '温和纤维'],
    seasonalNote: '冬春冷凉产地出品甜度高、帮薄无筋，特别适合平时吃生冷蔬菜胃胀的人。',
    cookingTip: '竖切四瓣，上汤炖煮、蒜蓉蒸或配菌菇煮汤都很清甜。',
    glycemicId: null,
    giRef: 20,
    giNote: '白菜类参考 GI 约 20，热量与碳水极低。',
  },
  {
    id: 'carrot',
    name: '胡萝卜',
    aliases: ['红萝卜', '甘荀'],
    category: '根茎薯芋',
    months: [10, 11, 12, 1, 2, 3],
    peakMonths: [10, 11, 12, 1],
    isStarchy: false,
    nutritionSummary: 'β-胡萝卜素（维生素 A 前体）极高，有益视力与皮肤黏膜健康。',
    keyNutrients: ['β-胡萝卜素', '钾', '膳食纤维'],
    seasonalNote: '秋冬收获的新鲜胡萝卜甜脆多汁；长时间冷库存放的常表皮发干、木质化。',
    cookingTip: '搭配少量食用油或肉蛋同炒/炖煮，脂溶性胡萝卜素吸收更好；别打烂泥。',
    glycemicId: 'carrot_boiled',
    giRef: 39,
    giNote: '煮胡萝卜参考 GI 39（低 GI），但原表生/部分批次测值达 71；整体碳水不高，整块炖炒更稳。',
  },
  {
    id: 'celery',
    name: '芹菜',
    aliases: ['香芹', '水芹', '西芹'],
    category: '深色绿叶',
    months: [10, 11, 12, 1, 2, 3, 4, 5],
    peakMonths: [11, 12, 1, 2, 3],
    isStarchy: false,
    nutritionSummary: '钾、芹菜素与不溶性膳食纤维丰富，芹菜叶的维 C 和胡萝卜素比茎更高。',
    keyNutrients: ['钾', '膳食纤维', '芹菜素', '叶酸'],
    seasonalNote: '冬春露地芹菜清香脆嫩、筋少；夏天高温易空心发苦。',
    cookingTip: '芹菜叶别扔，切碎摊蛋饼或煮汤；芹菜茎配豆干、百合或瘦肉快炒。',
    caution: '本身含钠在蔬菜里略高，炒时少放盐和生抽。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，高纤维低热量，有助延缓同餐主食升糖。',
  },
  {
    id: 'shiitake',
    name: '香菇',
    aliases: ['冬菇', '花菇', '鲜香菇', '平菇', '口蘑'],
    category: '菌菇类',
    months: [10, 11, 12, 1, 2, 3, 4],
    peakMonths: [11, 12, 1, 2],
    isStarchy: false,
    nutritionSummary: '富含菌菇多糖、膳食纤维、钾、B 族维生素，日晒干香菇还提供维生素 D。',
    keyNutrients: ['菌菇多糖', '膳食纤维', '钾', 'B族维生素'],
    seasonalNote: '秋冬昼夜温差大，低温慢长的冬菇肉厚菌伞紧、香气浓，远胜高温速生菇。',
    cookingTip: '鲜香菇配青菜清炒或炖鸡汤，自带天然鲜味，能明显减少盐和味精用量。',
    caution: '痛风急性期注意控制干香菇及浓菌菇汤摄入量。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，碳水含量很低，菌菇多糖与纤维对控糖很友好。',
  },

  // ── 春季核心（3–5 月） ────────────────────────────────────
  {
    id: 'spring_bamboo_shoot',
    name: '春笋',
    aliases: ['雷笋', '毛竹笋', '鲜笋'],
    category: '豆荚嫩茎',
    months: [3, 4, 5],
    peakMonths: [3, 4],
    isStarchy: false,
    nutritionSummary: '低脂低热量、高膳食纤维与钾，春季限定的清爽高纤食材。',
    keyNutrients: ['膳食纤维', '钾', '低脂', '低热量'],
    seasonalNote: '清明前后雨后春笋最脆嫩无渣，过了五月就迅速木质化变老。',
    cookingTip: '务必冷水下锅焯水 5 分钟去草酸涩味，再做油焖笋（少油版）或腌笃鲜。',
    caution: '含草酸与较多粗纤维，胃溃疡或易胃痛者少量食用并充分焯水。',
    glycemicId: null,
    giRef: 15,
    giNote: '竹笋参考 GI 约 15，高纤维低升糖。',
  },
  {
    id: 'shepherd_purse',
    name: '荠菜',
    aliases: ['护生草', '地菜'],
    category: '深色绿叶',
    months: [2, 3, 4],
    peakMonths: [3, 4],
    isStarchy: false,
    nutritionSummary: '钙、β-胡萝卜素、维生素 C 与膳食纤维在春季绿叶菜中格外突出。',
    keyNutrients: ['钙', 'β-胡萝卜素', '维C', '膳食纤维'],
    seasonalNote: '早春开花前的荠菜清香扑鼻，开花后茎秆变老失去嫩度。',
    cookingTip: '洗净焯水挤干，做荠菜豆腐羹、拌香干或包馄饨馅都非常鲜。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，碳水极低。',
  },
  {
    id: 'toon_sprouts',
    name: '香椿',
    aliases: ['香椿芽', '红油香椿'],
    category: '深色绿叶',
    months: [3, 4, 5],
    peakMonths: [4],
    isStarchy: false,
    nutritionSummary: '维生素 C、β-胡萝卜素、钙和钾密度很高，春季独有浓郁香气。',
    keyNutrients: ['维C', 'β-胡萝卜素', '钙', '植物多酚'],
    seasonalNote: '「雨前椿芽嫩无比」，谷雨前后头茬嫩芽风味最好，且亚硝酸盐更低。',
    cookingTip: '一定要沸水焯烫 30–60 秒去除大部分亚硝酸盐，再切碎炒鸡蛋或拌豆腐。',
    caution: '现买现吃且必须焯水，避免久放导致亚硝酸盐升高。',
    glycemicId: null,
    giRef: 15,
    giNote: '嫩芽类参考 GI 约 15，作为配菜对血糖几乎无影响。',
  },
  {
    id: 'asparagus',
    name: '芦笋',
    aliases: ['绿芦笋', '石刁柏'],
    category: '豆荚嫩茎',
    months: [3, 4, 5, 6],
    peakMonths: [4, 5],
    isStarchy: false,
    nutritionSummary: '叶酸、维生素 K、芦丁与硒含量出色，热量极低，健身减脂常备。',
    keyNutrients: ['叶酸', '维K', '芦丁', '低热量'],
    seasonalNote: '春夏露地新发的芦笋嫩茎脆甜无老筋，反季进口/冷库笋常茎尾木质化。',
    cookingTip: '削去根部老皮，沸水焯 1 分钟或少油清炒虾仁，脆嫩不流失叶酸。',
    caution: '嘌呤在蔬菜中属中等偏上，痛风急性发作期适量。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15（《中国食物成分表》实测值），极低升糖。',
  },
  {
    id: 'broad_bean',
    name: '鲜蚕豆',
    aliases: ['蚕豆', '胡豆', '罗汉豆'],
    category: '豆荚嫩茎',
    months: [4, 5, 6],
    peakMonths: [4, 5],
    isStarchy: true,
    nutritionSummary: '鲜嫩豆类同时提供植物蛋白、B 族维生素、钾和膳食纤维，饱腹感强。',
    keyNutrients: ['植物蛋白', '膳食纤维', '钾', 'B族维生素'],
    seasonalNote: '晚春初夏新鲜青蚕豆粉糯清香，其余季节多为油炸干豆，负担重得多。',
    cookingTip: '葱油焖嫩蚕豆或配雪菜清炒，连薄嫩豆皮一起吃纤维更足；吃多了主食减两口。',
    caution: '蚕豆病（G6PD 缺乏症）人群绝对禁食。',
    glycemicId: 'peas',
    giRef: 42,
    giNote: '鲜豆类参考 GI 约 38–42（低 GI），但含一定淀粉，多吃时可略减米饭。',
  },
  {
    id: 'garlic_bolt',
    name: '蒜薹',
    aliases: ['蒜苔', '蒜毫'],
    category: '豆荚嫩茎',
    months: [4, 5, 6],
    peakMonths: [4, 5],
    isStarchy: false,
    nutritionSummary: '含大蒜素、维生素 C 与膳食纤维，清香提味且不易发蔫。',
    keyNutrients: ['大蒜素', '维C', '膳食纤维'],
    seasonalNote: '春末新抽的蒜薹脆甜多汁；秋冬冷库蒜薹常表皮起皱、辛辣偏老。',
    cookingTip: '切段配瘦肉丝或鸡蛋大火快炒，少油少盐就能很下饭。',
    glycemicId: null,
    giRef: 15,
    giNote: '葱蒜嫩茎类参考 GI 约 15，碳水偏低、控糖较稳。',
  },
  {
    id: 'chinese_chives',
    name: '春韭菜',
    aliases: ['韭菜', '头刀韭菜'],
    category: '深色绿叶',
    months: [2, 3, 4, 5],
    peakMonths: [3, 4],
    isStarchy: false,
    nutritionSummary: '富含胡萝卜素、维生素 C、硫化物与不溶性膳食纤维，促进肠道蠕动。',
    keyNutrients: ['胡萝卜素', '维C', '硫化物', '膳食纤维'],
    seasonalNote: '「春食则香，夏食则臭」，早春头茬韭菜最鲜嫩不辣胃，夏季高温易老且纤维扎胃。',
    cookingTip: '韭菜炒鸡蛋、韭菜豆芽快炒，快熟出锅保留嫩度。',
    caution: '胃食管反流或肠易激人群晚餐少吃，避免夜间反酸胀气。',
    glycemicId: null,
    giRef: 15,
    giNote: '葱蒜叶类参考 GI 约 15，升糖负担极低。',
  },
  {
    id: 'celtuce',
    name: '莴笋',
    aliases: ['莴苣', '青笋', '香笋'],
    category: '深色绿叶',
    months: [3, 4, 5, 6, 10, 11],
    peakMonths: [4, 5, 10],
    isStarchy: false,
    nutritionSummary: '高钾低钠，且莴笋叶的 β-胡萝卜素、维 C 与钙远高于茎部。',
    keyNutrients: ['高钾低钠', '维C', 'β-胡萝卜素', '膳食纤维'],
    seasonalNote: '春秋凉爽期生长的莴笋肉质碧绿脆爽不空心；盛夏反季易发苦抽薹。',
    cookingTip: '笋茎切片清炒木耳/鸡胸，嫩叶别丢，蒜蓉快炒或煮面汤很营养。',
    glycemicId: null,
    giRef: 15,
    giNote: '莴苣类参考 GI 约 15，低糖低卡。',
  },
  {
    id: 'romaine_oil',
    name: '油麦菜',
    aliases: ['生菜', '凤尾生菜', '油麦'],
    category: '深色绿叶',
    months: [3, 4, 5, 6, 9, 10, 11],
    peakMonths: [4, 5, 10],
    isStarchy: false,
    nutritionSummary: '叶酸、钾、维生素 A 原与水分充足，草酸低、入口脆嫩无涩感。',
    keyNutrients: ['叶酸', '钾', 'β-胡萝卜素', '低草酸'],
    seasonalNote: '春秋温和气候下长势最好，清香微甜；酷暑季易发苦。',
    cookingTip: '蒜蓉大火快炒或白灼，30 秒断生即可，少放豆豉酱控钠。',
    glycemicId: null,
    giRef: 15,
    giNote: '生菜/油麦菜参考 GI 约 15，餐前先吃非常适合控糖。',
  },
  {
    id: 'bok_choy',
    name: '上海青',
    aliases: ['小油菜', '青菜', '小白菜', '鸡毛菜'],
    category: '深色绿叶',
    months: [3, 4, 5, 6, 9, 10, 11, 12],
    peakMonths: [4, 5, 10, 11],
    isStarchy: false,
    nutritionSummary: '钙含量媲美牛奶（每 100g 约 100mg 以上）且草酸极低，维 C 与叶酸丰富。',
    keyNutrients: ['高钙低草酸', '维C', '叶酸', 'β-胡萝卜素'],
    seasonalNote: '春秋及初冬最鲜嫩多汁，不易有苦味，是最百搭的日常深色绿叶菜。',
    cookingTip: '香菇油菜或沸水白灼滴几滴香油，5 分钟出锅补齐深色绿叶。',
    glycemicId: null,
    giRef: 15,
    giNote: '叶菜参考 GI 约 15，几乎不影响餐后血糖。',
  },
  {
    id: 'cabbage',
    name: '卷心菜',
    aliases: ['包菜', '甘蓝', '圆白菜', '手撕包菜', '紫甘蓝'],
    category: '十字花科',
    months: [3, 4, 5, 6, 10, 11, 12],
    peakMonths: [4, 5, 11],
    isStarchy: false,
    nutritionSummary: '富含维生素 C、维生素 K、叶酸与维生素 U（S-甲基蛋氨酸），对胃黏膜友好。',
    keyNutrients: ['维C', '维K', '十字花科', '护胃温和'],
    seasonalNote: '春秋新包菜松脆甘甜（如春甘蓝/牛心包菜），比厚硬久存的老包菜好消化。',
    cookingTip: '手撕成块大火少油快炒（少放猪油），或切细丝配酸奶/油醋做清爽沙拉。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，低热量高饱腹，减脂控糖都百搭。',
  },

  // ── 夏季核心（6–8 月） ────────────────────────────────────
  {
    id: 'water_spinach',
    name: '空心菜',
    aliases: ['蕹菜', '通菜', '竹叶菜'],
    category: '深色绿叶',
    months: [5, 6, 7, 8, 9],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '钾、钙、β-胡萝卜素与膳食纤维丰富，适合夏季出汗后补钾补水。',
    keyNutrients: ['钾', 'β-胡萝卜素', '钙', '膳食纤维'],
    seasonalNote: '喜高温高湿，盛夏吃最脆嫩清香；冬春大棚空心菜常茎老味淡。',
    cookingTip: '大火快炒蒜蓉空心菜，可先沸水轻焯 15 秒去草酸再炒，颜色更翠绿。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，极低升糖负荷。',
  },
  {
    id: 'amaranth',
    name: '苋菜',
    aliases: ['红苋菜', '青苋菜', '米苋'],
    category: '深色绿叶',
    months: [5, 6, 7, 8, 9],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '钙、铁、叶酸与钾含量在夏季叶菜中都很突出，红苋菜还含甜菜红素。',
    keyNutrients: ['钙', '铁', '叶酸', '甜菜红素'],
    seasonalNote: '「六月苋，当鸡蛋」，盛夏当季苋菜软滑清甜，补充夏季深色蔬菜缺口。',
    cookingTip: '沸水轻焯去草酸后蒜蓉清炒，或做上汤皮蛋/豆腐苋菜，柔和好入口。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，控糖减脂放心吃。',
  },
  {
    id: 'luffa',
    name: '丝瓜',
    aliases: ['胜瓜', '水瓜'],
    category: '瓜茄类',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '含水量超 94%，热量极低，提供维生素 C、钾与柔和果胶，清润不寒胃。',
    keyNutrients: ['高水分', '低热量', '维C', '钾'],
    seasonalNote: '夏秋盛产期丝瓜嫩籽清甜无苦味；反季大棚丝瓜易干瘪或带涩。',
    cookingTip: '滚刀切块，配鸡蛋、蛤蜊或嫩豆腐煮清汤，5 分钟快手菜。',
    caution: '若尝到明显发苦请立刻丢弃（可能含苦味葫芦素，不可食用）。',
    glycemicId: null,
    giRef: 15,
    giNote: '瓜类非淀粉蔬菜参考 GI 约 15，升糖负担极低。',
  },
  {
    id: 'bitter_melon',
    name: '苦瓜',
    aliases: ['凉瓜'],
    category: '瓜茄类',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '维生素 C 含量高（每 100g 约 56mg），富含钾、膳食纤维与苦瓜皂苷。',
    keyNutrients: ['高维C', '膳食纤维', '钾', '低热量'],
    seasonalNote: '盛夏自然光照足，苦瓜脆爽回甘；反季苦瓜往往苦涩生硬。',
    cookingTip: '刮净内侧白色瓤、切片焯水 30 秒再炒鸡蛋，能大幅减轻苦味、肠胃更舒服。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，碳水极低；注意它只是低 GI 好菜，不能替代降糖药物。',
  },
  {
    id: 'wax_gourd',
    name: '冬瓜',
    aliases: ['小冬瓜', '白瓜'],
    category: '瓜茄类',
    months: [6, 7, 8, 9, 10],
    peakMonths: [7, 8, 9],
    isStarchy: false,
    nutritionSummary: '含水量约 96%、极低钠低热量（约 12 kcal/100g），富含钾，控水肿利尿。',
    keyNutrients: ['极低热量', '高钾低钠', '高水分'],
    seasonalNote: '夏秋成熟的老冬瓜肉质紧实耐煮、清甜无酸气，且耐存放。',
    cookingTip: '冬瓜海带排骨汤、虾皮冬瓜汤，少盐提鲜，夏天没胃口也能轻松吃够蔬菜。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，几乎不含碳水，控糖减脂理想配菜。',
  },
  {
    id: 'cucumber',
    name: '黄瓜',
    aliases: ['青瓜', '旱黄瓜', '水果黄瓜'],
    category: '瓜茄类',
    months: [5, 6, 7, 8, 9],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '水分超 95%、热量极低，提供钾与清脆口感，带皮吃膳食纤维更多。',
    keyNutrients: ['高水分', '低热量', '钾', '低糖'],
    seasonalNote: '夏令露地黄瓜瓜香浓郁、脆甜多汁；冬季大棚黄瓜常水分寡淡、偏凉胃。',
    cookingTip: '洗净直接当加餐、拍黄瓜或炒鸡丁/木耳；肠胃怕凉者清炒比生吃更舒服。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，极低升糖负荷，两餐间防饿解馋优选。',
  },
  {
    id: 'tomato',
    name: '西红柿',
    aliases: ['番茄', '圣女果', '小番茄'],
    category: '瓜茄类',
    months: [5, 6, 7, 8, 9],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '番茄红素、维生素 C 与钾含量丰富，熟吃更利番茄红素吸收。',
    keyNutrients: ['番茄红素', '维C', '钾', '有机酸'],
    seasonalNote: '夏季自然晒熟的沙瓤番茄酸甜多汁；冬季反季催熟番茄常硬芯寡淡、酸涩。',
    cookingTip: '挑蒂绿、果肩微沙、掂着沉的；番茄炒蛋少油少糖，或直接做番茄豆腐菌菇汤。',
    glycemicId: null,
    giRef: 15,
    giNote: '鲜番茄 GI 约 15（极低）；注意市售番茄沙司/番茄酱常额外加糖，看清配料表。',
  },
  {
    id: 'eggplant',
    name: '茄子',
    aliases: ['紫茄子', '长茄子', '圆茄子'],
    category: '瓜茄类',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '紫皮富含花青素与芦丁，果肉含钾与膳食纤维，本身热量很低。',
    keyNutrients: ['花青素', '钾', '膳食纤维', '低热量'],
    seasonalNote: '夏秋应季茄子籽嫩皮薄、绵软清香；冬季反季茄子常皮厚发柴、吸油更多。',
    cookingTip: '茄子极易吸油，别油炸红烧！改为整条蒸熟手撕配蒜泥生抽，鲜香又低脂。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，本身极低升糖，控糖与减脂关键在于用蒸/少油拌替代过油烧茄子。',
  },
  {
    id: 'okra',
    name: '秋葵',
    aliases: ['黄秋葵', '羊角豆'],
    category: '豆荚嫩茎',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '黏液富含可溶性膳食纤维（果胶/多糖），同时含叶酸、钾与钙，护胃又稳糖。',
    keyNutrients: ['可溶性纤维', '叶酸', '钾', '护胃黏液'],
    seasonalNote: '盛夏高光高温下才嫩脆清甜；过季秋葵容易发老起粗筋，嚼不动。',
    cookingTip: '整根沸水焯 1–2 分钟再去蒂切段（保住黏液），蘸少许生抽芥末或蒸蛋都很稳。',
    glycemicId: null,
    giRef: 20,
    giNote: 'GI 约 20，黏液中的可溶性纤维有助延缓胃排空与餐后血糖上升。',
  },
  {
    id: 'edamame',
    name: '毛豆',
    aliases: ['青毛豆', '嫩大豆'],
    category: '豆荚嫩茎',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '蔬菜里的蛋白冠军（约 13g/100g），富含膳食纤维、钾、叶酸与大豆异黄酮。',
    keyNutrients: ['优质植物蛋白', '膳食纤维', '钾', '叶酸'],
    seasonalNote: '夏秋新鲜毛豆清甜饱满，是最适合年轻人的高蛋白低糖零食与配菜。',
    cookingTip: '盐水清煮（少放盐）或剥粒炒鸡丁/丝瓜，比夜宵烤串健康得多。',
    glycemicId: 'soybean',
    giRef: 18,
    giNote: 'GI 约 18，高蛋白高纤维、极低升糖，是控糖和素食人群的黄金食材。',
  },
  {
    id: 'green_beans',
    name: '四季豆',
    aliases: ['豆角', '芸豆', '刀豆', '豇豆'],
    category: '豆荚嫩茎',
    months: [5, 6, 7, 8, 9],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '提供膳食纤维、钾、叶酸与植物蛋白，耐嚼有饱腹感。',
    keyNutrients: ['膳食纤维', '钾', '叶酸', '植物蛋白'],
    seasonalNote: '夏秋露地豆角肉厚无老筋、豆香足。',
    cookingTip: '先焯水透熟再炒，或焖炖至彻底软熟无生豆腥味。',
    caution: '生四季豆含植物血球凝集素，必须彻底煮熟焖透，半生不熟会导致恶心呕吐！',
    glycemicId: 'green_beans',
    giRef: 27,
    giNote: '《中国食物成分表》实测 GI 27（低 GI），稳糖表现优秀。',
  },
  {
    id: 'sweet_corn',
    name: '甜玉米',
    aliases: ['玉米', '鲜玉米', '水果玉米', '黏玉米'],
    category: '根茎薯芋',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: true,
    nutritionSummary: '富含叶黄素/玉米黄质（护眼）、膳食纤维与 B 族维生素，属于全谷物主食替代。',
    keyNutrients: ['叶黄素', '膳食纤维', '全谷物', 'B族维生素'],
    seasonalNote: '夏秋新掰的鲜玉米清甜爆汁；长期冷冻的常失水发硬。',
    cookingTip: '清蒸或水煮最原味；吃一根玉米时，当餐米饭/面条减半，别当纯蔬菜额外炫。',
    caution: '属高碳水谷物类，控糖者优先选甜玉米（GI 55）而非升糖更快的糯玉米。',
    glycemicId: 'corn_sweet',
    giRef: 55,
    giNote: '煮甜玉米实测 GI 55（低 GI 上限），适合替代部分白米饭，但不宜叠加米饭多吃。',
  },
  {
    id: 'malabar_spinach',
    name: '木耳菜',
    aliases: ['落葵', '潺菜', '豆腐菜'],
    category: '深色绿叶',
    months: [6, 7, 8, 9],
    peakMonths: [7, 8],
    isStarchy: false,
    nutritionSummary: '叶厚多汁含天然植物黏液，钙、铁、维 C 与胡萝卜素丰富，草酸很低。',
    keyNutrients: ['高钙低草酸', '维C', '胡萝卜素', '护胃黏液'],
    seasonalNote: '夏季耐热蔬菜，病虫害极少、少用药，滑嫩解暑很适合肠胃怕糙的人。',
    cookingTip: '蒜蓉清炒或做木耳菜豆腐鸡蛋汤，滑嫩爽口。',
    glycemicId: null,
    giRef: 15,
    giNote: '绿叶菜参考 GI 约 15，碳水极低。',
  },

  // ── 秋季核心（9–11 月） ────────────────────────────────────
  {
    id: 'lotus_root',
    name: '莲藕',
    aliases: ['藕', '脆藕', '粉藕', '九孔藕', '七孔藕'],
    category: '根茎薯芋',
    months: [8, 9, 10, 11, 12, 1, 2],
    peakMonths: [9, 10, 11, 12],
    isStarchy: true,
    nutritionSummary: '维生素 C（约 44mg/100g）、钾与膳食纤维突出，兼具蔬菜与温和主食优点。',
    keyNutrients: ['维C', '钾', '膳食纤维', '温和淀粉'],
    seasonalNote: '秋冬新挖的莲藕清脆或粉糯分明，营养与风味最佳；春末夏初老藕易发黑发柴。',
    cookingTip: '清炒选脆藕（九孔白花），炖排骨汤选粉藕（七孔红花）；多吃时米饭略减。',
    caution: '碳水约 11–16g/100g，粉藕淀粉更高，控糖/减脂时建议替代部分米饭。',
    glycemicId: null,
    giRef: 33,
    giNote: '参考 GI 约 33（低 GI），比白米饭稳很多，但仍有淀粉，建议计入主食份量。',
  },
  {
    id: 'yam',
    name: '山药',
    aliases: ['铁棍山药', '淮山', '怀山药'],
    category: '根茎薯芋',
    months: [9, 10, 11, 12, 1, 2, 3],
    peakMonths: [10, 11, 12],
    isStarchy: true,
    nutritionSummary: '富含黏液多糖、钾与抗性淀粉，质地温和易消化，是脾胃偏弱者的优质主食菜。',
    keyNutrients: ['黏液多糖', '钾', '抗性淀粉', '护胃'],
    seasonalNote: '霜降后采挖的铁棍山药干面香甜、黏液足，秋冬炖煮或蒸吃非常舒服。',
    cookingTip: '削皮戴手套防手痒；脆山药切片炒木耳，面山药整段蒸熟当部分主食。',
    caution: '属薯芋淀粉类，吃 100g 面山药约等于少吃小半碗米饭。',
    glycemicId: 'yam',
    giRef: 51,
    giNote: '《中国食物成分表》实测 GI 51（低 GI），比白米饭平缓，适合替代一部分精白主食。',
  },
  {
    id: 'taro',
    name: '芋头',
    aliases: ['毛芋', '荔浦芋头', '芋艿'],
    category: '根茎薯芋',
    months: [9, 10, 11, 12, 1],
    peakMonths: [10, 11, 12],
    isStarchy: true,
    nutritionSummary: '钾、膳食纤维与黏液蛋白丰富，热量低于同等重量米饭，饱腹感好。',
    keyNutrients: ['钾', '膳食纤维', '饱腹主食', 'B族维生素'],
    seasonalNote: '秋冬当季新芋粉糯清香，不用加糖就很好吃。',
    cookingTip: '带皮整颗蒸熟蘸少许生抽，或与排骨/青菜同炖；避免做成重糖芋泥或拔丝芋头。',
    caution: '属淀粉类根茎，吃芋头时当餐米面减半；生芋黏液易致手痒，削皮可戴手套。',
    glycemicId: 'taro',
    giRef: 48,
    giNote: '蒸芋头实测 GI 48（低 GI），整块蒸吃比打成芋泥稳得多。',
  },
  {
    id: 'pumpkin',
    name: '老南瓜',
    aliases: ['南瓜', '贝贝南瓜', '板栗南瓜', '蜜本南瓜'],
    category: '瓜茄类',
    months: [8, 9, 10, 11, 12],
    peakMonths: [9, 10, 11],
    isStarchy: true,
    nutritionSummary: 'β-胡萝卜素、钾与果胶丰富，口感绵甜，护眼又易消化。',
    keyNutrients: ['β-胡萝卜素', '钾', '果胶'],
    seasonalNote: '夏末秋初成熟的老南瓜自然糖化后粉甜香浓，存放到初冬依然风味在线。',
    cookingTip: '带皮切块清蒸替代部分主食，别加白糖焖煮，也不建议打成稀南瓜糊。',
    caution: '老南瓜/贝贝南瓜淀粉和升糖指数都不低，控糖人群控制份量并扣减主食！',
    glycemicId: 'pumpkin',
    giRef: 75,
    giNote: '《中国食物成分表》实测 GI 75（高 GI）！不过水分高于米饭，控制一小块并配绿叶菜和蛋白更稳。',
  },
  {
    id: 'sweet_potato',
    name: '红薯',
    aliases: ['地瓜', '甘薯', '蜜薯', '紫薯', '红苕'],
    category: '根茎薯芋',
    months: [9, 10, 11, 12, 1, 2],
    peakMonths: [10, 11, 12],
    isStarchy: true,
    nutritionSummary: '富含 β-胡萝卜素（红心）、花青素（紫薯）、钾与膳食纤维，优质薯类主食。',
    keyNutrients: ['膳食纤维', 'β-胡萝卜素', '钾', '花青素'],
    seasonalNote: '秋季收获经短暂糖化后的新薯甜糯细腻，比次年春夏发芽干瘪的陈薯好吃太多。',
    cookingTip: '整块蒸或煮更稳，放至温热吃抗性淀粉更多；烤蜜薯虽香但升糖快，一次吃半个。',
    caution: '属于主食而非普通蔬菜；胃易反酸者别空腹大量吃烤红薯。',
    glycemicId: 'sweet_potato_red',
    giRef: 77,
    giNote: '红薯（煮）实测 GI 77（高 GI），山芋/白薯 GI 54；控糖建议选蒸白薯/紫薯并替换米饭。',
  },
  {
    id: 'potato',
    name: '土豆',
    aliases: ['马铃薯', '洋芋', '新土豆'],
    category: '根茎薯芋',
    months: [5, 6, 7, 8, 9, 10],
    peakMonths: [6, 7, 8, 9],
    isStarchy: true,
    nutritionSummary: '钾和维生素 C 含量都很可观，整块蒸煮饱腹感极强，是全能薯类主食。',
    keyNutrients: ['高钾', '维C', '高饱腹', '淀粉主食'],
    seasonalNote: '夏秋各地新土豆皮薄脆嫩、不发芽；发芽或变绿的土豆含龙葵碱切勿食用。',
    cookingTip: '吃土豆丝盖饭等于「碳水叠碳水」！吃土豆菜时把米饭减半，或整块蒸吃更稳。',
    caution: '发芽发绿部分必须弃用；控糖避免土豆泥（GI 87）和炸薯条。',
    glycemicId: 'potato_steamed',
    giRef: 65,
    giNote: '蒸土豆 GI 65（中 GI）、土豆泥 GI 87（高 GI）；整块蒸煮略放凉再吃，升糖平缓得多。',
  },
  {
    id: 'water_bamboo',
    name: '茭白',
    aliases: ['高笋', '茭笋'],
    category: '豆荚嫩茎',
    months: [5, 6, 9, 10, 11],
    peakMonths: [9, 10],
    isStarchy: false,
    nutritionSummary: '高钾低钠、低热量低脂肪，口感清甜细嫩，江南秋季餐桌佳品。',
    keyNutrients: ['高钾低钠', '低热量', '膳食纤维'],
    seasonalNote: '秋茭最为肥白脆嫩，错季很难买到新鲜无黑心的嫩茭白。',
    cookingTip: '切丝沸水轻焯 30 秒去草酸，配青椒瘦肉或毛豆清炒，清爽不油腻。',
    caution: '含一定草酸，焯水后再炒更稳妥。',
    glycemicId: null,
    giRef: 15,
    giNote: '非淀粉嫩茎参考 GI 约 15，低热量低升糖。',
  },
  {
    id: 'zucchini',
    name: '西葫芦',
    aliases: ['角瓜', '茭瓜', '嫩南瓜'],
    category: '瓜茄类',
    months: [4, 5, 6, 9, 10],
    peakMonths: [5, 9, 10],
    isStarchy: false,
    nutritionSummary: '水分高、热量低（约 19 kcal/100g），富含钾与维生素 C，温和好消化。',
    keyNutrients: ['低热量', '钾', '维C', '温和易消化'],
    seasonalNote: '春末与初秋应季西葫芦瓜肉细嫩清甜；冬天冷库反季货易发老带苦。',
    cookingTip: '切片大火快炒虾仁/鸡蛋（别炒太久出水），或擦丝做低卡鸡蛋饼。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，碳水极低，减脂晚餐与控糖餐盘常备。',
  },
  {
    id: 'bell_pepper',
    name: '青椒',
    aliases: ['彩椒', '甜椒', '柿子椒', '灯笼椒'],
    category: '瓜茄类',
    months: [5, 6, 7, 8, 9, 10],
    peakMonths: [7, 8, 9],
    isStarchy: false,
    nutritionSummary: '维生素 C 之王（彩椒可达 100mg+/100g），红黄彩椒还富含 β-胡萝卜素。',
    keyNutrients: ['超高维C', 'β-胡萝卜素', '钾', '低热量'],
    seasonalNote: '夏秋自然光照充足时肉厚清甜、维 C 更高；冬季反季甜椒价贵且风味淡。',
    cookingTip: '甜椒可直接洗净生吃或快炒断生，避免久炖破坏维生素 C。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，碳水很少，是极佳的控糖高维 C 蔬菜。',
  },
  {
    id: 'onion',
    name: '洋葱',
    aliases: ['紫洋葱', '圆葱', '白洋葱'],
    category: '根茎薯芋',
    months: [5, 6, 7, 8, 9, 10],
    peakMonths: [6, 7, 8],
    isStarchy: false,
    nutritionSummary: '富含槲皮素（紫洋葱更高）、有机硫化物与低聚果糖（益生元），助心血管与肠道健康。',
    keyNutrients: ['槲皮素', '益生元', '硫化物', '钾'],
    seasonalNote: '夏秋新收洋葱脆甜辛辣度适中、水分足，炒熟后自带柔和甜香。',
    cookingTip: '配牛肉、鸡蛋或木耳快炒；肠胃敏感易胀气者熟吃比生吃更舒服。',
    glycemicId: null,
    giRef: 15,
    giNote: 'GI 约 15，虽炒熟带甜味但升糖极慢，还含益生元低聚糖。',
  },
]

const indexById = new Map<string, SeasonalVegetable>(ENTRIES.map((v) => [v.id, v]))

function normalizeMonth(month: number): number {
  const m = Math.trunc(month)
  if (!Number.isFinite(m) || m < 1 || m > 12) return new Date().getMonth() + 1
  return m
}

function seasonOfMonth(month: number): SeasonSpec {
  const m = normalizeMonth(month)
  return SEASONS.find((s) => s.months.includes(m)) ?? SEASONS[0]!
}

function seasonStatus(veg: SeasonalVegetable, month: number): SeasonStatus {
  const m = normalizeMonth(month)
  if (veg.peakMonths.includes(m)) return 'peak'
  if (veg.months.includes(m)) return 'in_season'
  return 'off_season'
}

/**
 * 把月份数组压成易读中文区间，自动处理跨年（如 [11,12,1,2,3] → "11月–次年3月"）。
 */
function formatMonths(months: readonly number[]): string {
  const unique = [...new Set(months.filter((m) => m >= 1 && m <= 12))].sort((a, b) => a - b)
  if (unique.length === 0) return '全年'
  if (unique.length === 12) return '全年'
  if (unique.length === 1) return `${unique[0]}月`

  // 拆成连续区间
  const runs: Array<[number, number]> = []
  let start = unique[0]!
  let prev = unique[0]!
  for (let i = 1; i < unique.length; i += 1) {
    const cur = unique[i]!
    if (cur === prev + 1) {
      prev = cur
    } else {
      runs.push([start, prev])
      start = cur
      prev = cur
    }
  }
  runs.push([start, prev])

  // 若首段从 1 月开始且末段到 12 月结束，合并成跨年区间（如 11月–次年3月）
  if (runs.length >= 2 && runs[0]![0] === 1 && runs[runs.length - 1]![1] === 12) {
    const first = runs.shift()!
    const last = runs.pop()!
    const wrapped = `${last[0]}月–次年${first[1]}月`
    const middle = runs.map(([a, b]) => (a === b ? `${a}月` : `${a}–${b}月`))
    return [wrapped, ...middle].join('、')
  }

  return runs.map(([a, b]) => (a === b ? `${a}月` : `${a}–${b}月`)).join('、')
}

const DIRECT_GI_VEG_IDS = new Set([
  'spinach',
  'carrot',
  'green_beans',
  'sweet_corn',
  'yam',
  'taro',
  'pumpkin',
  'sweet_potato',
  'potato',
])

const resolvedGiCache = new Map<string, ResolvedVegGlycemic>()

function resolveGlycemic(veg: SeasonalVegetable): ResolvedVegGlycemic {
  const cached = resolvedGiCache.get(veg.id)
  if (cached) return cached
  const food = veg.glycemicId !== null ? GlycemicIndex.byId(veg.glycemicId) : null
  const gi = food?.gi ?? veg.giRef
  const grade = food?.grade ?? GlycemicGrade.of(gi)
  const matchedName = food?.name ?? null
  const isDirectMatch = food !== null && DIRECT_GI_VEG_IDS.has(veg.id)
  const queryText = food !== null ? food.name : '蔬菜'
  const out: ResolvedVegGlycemic = {
    gi,
    grade,
    food,
    queryText,
    matchedName,
    isDirectMatch,
    note: veg.giNote,
  }
  resolvedGiCache.set(veg.id, out)
  return out
}

/** 所有蔬菜的 [名称/别名, 条目] 按长度降序排列，用于最长不重叠匹配，避免短别名抢占长菜名。 */
const MATCH_TOKENS: ReadonlyArray<readonly [string, SeasonalVegetable]> = (() => {
  const pairs: Array<[string, SeasonalVegetable]> = []
  for (const veg of ENTRIES) {
    for (const raw of [veg.name, ...veg.aliases]) {
      const t = raw.trim()
      if (t.length >= 2) pairs.push([t, veg])
    }
  }
  return pairs.sort((a, b) => b[0].length - a[0].length)
})()

const NON_FRESH_CATEGORIES = new Set(['零食', '饮料', '饮品', '甜点', '调味', '油脂', '酒水'])

/** 加工零食、调味酱、食用油、淀粉/粉面、饮品与腌制品：仅借用了蔬菜名，不应判为新鲜反季蔬菜。 */
const PROCESSED_VEG_PATTERN =
  /味薯片|脆片|薯片|番茄酱|番茄沙司|西红柿酱|香菇酱|辣椒酱|沙拉酱|玉米油|玉米面|玉米淀粉|玉米片|玉米糊|爆米花|冬瓜茶|冬瓜糖|土豆粉|土豆泥粉|红薯粉|红薯淀粉|洋葱圈|萝卜干|萝卜糕|腌萝卜|泡萝卜|酸萝卜|紫薯面包|红薯面包|胡萝卜汁|果蔬汁|怪味蚕豆|兰花豆|芸豆卷|牛肉干|鸡肉肠|火腿肠|罐头|果脯|蔬菜干|果蔬脆/

const PROCESSED_SUFFIX_PATTERN = /(味|酱|沙司|油|淀粉|茶|汁|脆片|薯片|面包|饼干|蛋糕|糖|罐头|脯)$/

function isProcessedFoodName(name: string, category?: string): boolean {
  if (category && NON_FRESH_CATEGORIES.has(category.trim())) return true
  const s = name.trim()
  if (s.length < 2) return true
  if (PROCESSED_VEG_PATTERN.test(s)) return true
  if (PROCESSED_SUFFIX_PATTERN.test(s)) return true
  return false
}

/**
 * 在单道食物名中做跨全库的最长不重叠匹配，返回实际命中的蔬菜（如「清炒胡萝卜」只命中胡萝卜而不误命中白萝卜）。
 */
function matchVegetablesInFood(foodName: string, category?: string): SeasonalVegetable[] {
  const s = foodName.trim()
  if (s.length < 2 || isProcessedFoodName(s, category)) return []

  const occupied = new Uint8Array(s.length)
  const hits: Array<{ pos: number; veg: SeasonalVegetable }> = []
  const seen = new Set<string>()

  for (const [token, veg] of MATCH_TOKENS) {
    if (seen.has(veg.id)) continue
    let from = 0
    while (from <= s.length - token.length) {
      const idx = s.indexOf(token, from)
      if (idx === -1) break
      let overlap = false
      for (let i = idx; i < idx + token.length; i += 1) {
        if (occupied[i] === 1) {
          overlap = true
          break
        }
      }
      if (!overlap) {
        for (let i = idx; i < idx + token.length; i += 1) occupied[i] = 1
        seen.add(veg.id)
        hits.push({ pos: idx, veg })
        break
      }
      from = idx + 1
    }
  }

  return hits.sort((a, b) => a.pos - b.pos).map((h) => h.veg)
}

function eatenVegIdSet(eaten: readonly string[]): Set<string> {
  const ids = new Set<string>()
  for (const item of eaten) {
    const s = item.trim()
    if (s.length < 2) continue
    for (const veg of matchVegetablesInFood(s)) ids.add(veg.id)
  }
  return ids
}

export const SeasonalVegetables = {
  SEASONS,
  CATEGORIES: VEGETABLE_CATEGORIES,
  entries: ENTRIES,

  SOURCE_NOTE:
    '应季月份参考中国主要露地菜区物候规律（南北方约有 2–4 周差异）；营养特点参考《中国食物成分表（标准版）》；实测 GI 来自本地升糖指数库，未单独入表的非淀粉菜按同类参考值标示。',

  currentMonth(now: number = Date.now()): number {
    return new Date(now).getMonth() + 1
  },

  seasonOfMonth,
  seasonStatus,
  formatMonths,
  resolveGlycemic,

  byId(id: string): SeasonalVegetable | null {
    return indexById.get(id) ?? null
  },

  isInSeason(veg: SeasonalVegetable, month: number): boolean {
    return veg.months.includes(normalizeMonth(month))
  },

  isPeakSeason(veg: SeasonalVegetable, month: number): boolean {
    return veg.peakMonths.includes(normalizeMonth(month))
  },

  /** 返回某个月全部应季蔬菜，核心盛产（peak）排在前面。 */
  inSeasonForMonth(month: number): SeasonalVegetable[] {
    const m = normalizeMonth(month)
    return ENTRIES.filter((v) => v.months.includes(m)).sort((a, b) => {
      const pa = a.peakMonths.includes(m) ? 0 : 1
      const pb = b.peakMonths.includes(m) ? 0 : 1
      if (pa !== pb) return pa - pb
      const sa = a.isStarchy ? 1 : 0
      const sb = b.isStarchy ? 1 : 0
      return sa - sb
    })
  },

  /**
   * 为饮食页推荐当季蔬菜：
   * - 优先取本月盛产（peak）应季菜；
   * - 尽量避开今天已经吃过的蔬菜（按最长精确匹配，不被单字或短词误伤）；
   * - 覆盖不同品类（至少包含深色绿叶与十字花科），若低碳模式则排除淀粉类蔬菜。
   */
  recommendForMeal(options: VegRecommendOptions = {}): SeasonalVegetable[] {
    const month =
      options.month !== undefined
        ? normalizeMonth(options.month)
        : SeasonalVegetables.currentMonth(options.now ?? Date.now())
    const limit = Math.max(1, Math.min(10, options.limit ?? 5))
    const eaten = [...(options.eatenNames ?? [])].map((s) => s.trim()).filter((s) => s.length >= 2)
    const eatenIds = eatenVegIdSet(eaten)
    const needDarkVeg = options.needDarkVeg === true
    const isLowCarb = options.isLowCarb === true

    const pool = SeasonalVegetables.inSeasonForMonth(month)
    const scored = pool.map((veg, idx) => {
      let score = veg.peakMonths.includes(month) ? 30 : 12
      if (eatenIds.has(veg.id)) score -= 25
      if (veg.category === '深色绿叶') score += needDarkVeg ? 16 : 8
      if (veg.category === '十字花科') score += needDarkVeg ? 10 : 6
      if (veg.isStarchy) {
        score += isLowCarb ? -30 : -6
      }
      return { veg, score, idx }
    })
    scored.sort((a, b) => b.score - a.score || a.idx - b.idx)

    // 先按品类多样性挑一轮，避免清一色全是绿叶菜或全是根茎
    const picked: SeasonalVegetable[] = []
    const usedIds = new Set<string>()
    const usedCats = new Map<VegetableCategory, number>()

    for (const item of scored) {
      if (picked.length >= limit) break
      if (isLowCarb && item.veg.isStarchy) continue
      const catCount = usedCats.get(item.veg.category) ?? 0
      const catCap = item.veg.category === '深色绿叶' ? 2 : 1
      if (catCount >= catCap) continue
      picked.push(item.veg)
      usedIds.add(item.veg.id)
      usedCats.set(item.veg.category, catCount + 1)
    }

    // 若不足 limit，补齐剩余高分当季菜（低碳模式依然不补淀粉菜）
    for (const item of scored) {
      if (picked.length >= limit) break
      if (usedIds.has(item.veg.id)) continue
      if (isLowCarb && item.veg.isStarchy) continue
      picked.push(item.veg)
      usedIds.add(item.veg.id)
    }

    return picked
  },

  /** 返回蔬菜本地实拍缩略图路径（192×192 暖底棚拍图）。 */
  imageUrl(vegOrId: SeasonalVegetable | string): string {
    const id = typeof vegOrId === 'string' ? vegOrId : vegOrId.id
    return `/vegetables/${id}.jpg`
  },

  /** 当该蔬菜在指定月份为反季时，返回醒目的中文提示；应季时返回 null。 */
  offSeasonNotice(veg: SeasonalVegetable, month: number): string | null {
    const m = normalizeMonth(month)
    if (veg.months.includes(m)) return null
    const range = formatMonths(veg.months)
    return `当前 ${m} 月属反季菜（自然应季：${range}）。反季大棚或久存冷库菜可能口感偏淡、纤维偏硬或偏寒凉，若吃着肠胃不舒服，建议优先换本月当季蔬菜。`
  },

  /**
   * 从用户餐食食物列表中识别出当前月份属于反季的新鲜蔬菜（去重，按餐食命中顺序）。
   * 自动排除零食/调味品/饮品等加工品，并跨全库做最长不重叠匹配，防止当季长词被反季短别名误判。
   */
  detectOffSeasonInFoods(
    foods: Iterable<string | FoodNameSample>,
    nowOrMonth: number = Date.now(),
  ): SeasonalVegetable[] {
    const month =
      nowOrMonth >= 1 && nowOrMonth <= 12
        ? normalizeMonth(nowOrMonth)
        : SeasonalVegetables.currentMonth(nowOrMonth)
    const out: SeasonalVegetable[] = []
    const seen = new Set<string>()
    for (const entry of foods) {
      const name = typeof entry === 'string' ? entry : entry.name
      const category = typeof entry === 'string' ? undefined : entry.category
      for (const veg of matchVegetablesInFood(name, category)) {
        if (veg.months.includes(month)) continue
        if (seen.has(veg.id)) continue
        seen.add(veg.id)
        out.push(veg)
      }
    }
    return out
  },

  /** 按名称、别名、分类、营养关键词、做法提示搜索；可叠加季节/品类/GI 筛选。 */
  search(query: string, filter: VegSearchFilter = {}): SeasonalVegetable[] {
    const month =
      filter.month !== undefined
        ? normalizeMonth(filter.month)
        : SeasonalVegetables.currentMonth(filter.now ?? Date.now())
    const seasonFilter = filter.season ?? 'all'
    const catFilter = filter.category ?? 'all'
    const giFilter = filter.giGrade ?? null
    const q = query.trim().toLowerCase()

    let list = [...ENTRIES]

    // 当用户输入具体搜索词且筛选停留在 'now' 时，跨全库检索以便反季菜也能被查到并明确标出「反季」。
    if (seasonFilter === 'off_season') {
      list = list.filter((v) => !v.months.includes(month))
    } else if (seasonFilter === 'now' && q === '') {
      list = list.filter((v) => v.months.includes(month))
    } else if (seasonFilter !== 'all' && seasonFilter !== 'now') {
      const targetMonths = SEASONS.find((s) => s.key === seasonFilter)?.months ?? []
      list = list.filter((v) => v.months.some((m) => targetMonths.includes(m)))
    }

    if (catFilter !== 'all') {
      list = list.filter((v) => v.category === catFilter)
    }

    if (giFilter) {
      list = list.filter((v) => resolveGlycemic(v).grade.key === giFilter)
    }

    const isOffSeasonQuery = q === '反季' || q === '反季节' || q === '反季节菜' || q === '非当季'
    if (isOffSeasonQuery) {
      list = list.filter((v) => seasonStatus(v, month) === 'off_season')
    } else if (q !== '') {
      list = list.filter((v) => {
        const gi = resolveGlycemic(v)
        const stLabel =
          seasonStatus(v, month) === 'off_season'
            ? '反季 反季节 非当季'
            : seasonStatus(v, month) === 'peak'
              ? '正当时 当季 盛产'
              : '应季 当季'
        const haystack = [
          v.name,
          ...v.aliases,
          v.category,
          v.nutritionSummary,
          ...v.keyNutrients,
          v.seasonalNote,
          v.cookingTip,
          v.giNote,
          gi.grade.label,
          stLabel,
        ]
          .join(' ')
          .toLowerCase()
        return haystack.includes(q)
      })
    }

    // 排序：当月盛产 > 当月应季 > 非当季；同级非淀粉在前
    const rankOf = (v: SeasonalVegetable): number => {
      const st = seasonStatus(v, month)
      if (st === 'peak') return 0
      if (st === 'in_season') return 1
      return 2
    }
    return list.sort((a, b) => {
      if (q !== '') {
        const exactA = a.name.toLowerCase() === q || a.aliases.some((al) => al.toLowerCase() === q) ? 0 : 1
        const exactB = b.name.toLowerCase() === q || b.aliases.some((al) => al.toLowerCase() === q) ? 0 : 1
        if (exactA !== exactB) return exactA - exactB
      }
      const ra = rankOf(a)
      const rb = rankOf(b)
      if (ra !== rb) return ra - rb
      return Number(a.isStarchy) - Number(b.isStarchy)
    })
  },
}
