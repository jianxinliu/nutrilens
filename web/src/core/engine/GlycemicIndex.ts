/**
 * 血糖生成指数（GI）分级与常见食物参考表。
 *
 * 分级依据中国营养学会 T/CNSS 018—2023《预包装食品血糖生成指数标示规范》：
 * 低 GI（0 < GI ≤ 55）、中 GI（55 < GI ≤ 70）、高 GI（GI > 70）。70 属于中 GI。
 */

export interface GlycemicGrade {
  readonly key: string
  readonly label: string
  readonly range: string
}

export const GlycemicGrade: {
  readonly LOW: GlycemicGrade
  readonly MEDIUM: GlycemicGrade
  readonly HIGH: GlycemicGrade
  of(gi: number): GlycemicGrade
} = {
  LOW: { key: 'low', label: '低 GI', range: '≤55' },
  MEDIUM: { key: 'medium', label: '中 GI', range: '55–70' },
  HIGH: { key: 'high', label: '高 GI', range: '>70' },

  of(gi: number): GlycemicGrade {
    if (gi <= 55.0) return GlycemicGrade.LOW
    if (gi <= 70.0) return GlycemicGrade.MEDIUM
    return GlycemicGrade.HIGH
  },
}

/**
 * 一条食物 GI 参考值。
 *
 * [name] 保留《中国食物成分表》附表的原始名称（含做法/品种），避免把「米饭」笼统写成一个数；
 * [aliases] 只用于把用户餐食里的常见叫法（白米饭、土豆、红薯等）对到具体的表项。
 * [note] 写同种食物的差异来源，提示数值不是固定常数。
 */
export interface GlycemicFood {
  id: string
  name: string
  category: string
  gi: number
  note: string
  aliases: string[]
  /** 非内置条目的来源说明（如「AI 联网补充」）；内置条目为空。 */
  source: string
  readonly grade: GlycemicGrade
}

/** Kotlin data class 构造器：校验 GI 范围与名称，并通过 getter 暴露分级。 */
export function GlycemicFood(
  id: string,
  name: string,
  category: string,
  gi: number,
  note = '',
  aliases: string[] = [],
  source = '',
): GlycemicFood {
  if (!(gi > 0.0 && gi <= 110.0)) throw new Error(`GI out of range: ${gi}`)
  if (name.trim() === '') throw new Error('food name must not be blank')
  const food: GlycemicFood = {
    id,
    name,
    category,
    gi,
    note,
    aliases,
    source,
    get grade(): GlycemicGrade {
      return GlycemicGrade.of(gi)
    },
  }
  return food
}

const CATEGORY_GRAIN = '谷类主食'
const CATEGORY_TUBER = '薯类'
const CATEGORY_BEAN = '豆类'
const CATEGORY_VEG = '蔬菜'
const CATEGORY_FRUIT = '水果'
const CATEGORY_NUT = '坚果'
const CATEGORY_DAIRY = '乳类与甜品'
const CATEGORY_DRINK = '饮料'
const CATEGORY_MIXED = '混合餐'
const CATEGORY_SUGAR = '糖与蜂蜜'
/** AI 补充条目里分类对不上内置品类时的落点。 */
const CATEGORY_OTHER = '其他'

/** 展示顺序：主食在前，糖与蜂蜜最后，「其他」收尾。 */
const categories: string[] = [
  CATEGORY_GRAIN, CATEGORY_TUBER, CATEGORY_BEAN, CATEGORY_VEG, CATEGORY_FRUIT,
  CATEGORY_NUT, CATEGORY_DAIRY, CATEGORY_DRINK, CATEGORY_MIXED, CATEGORY_SUGAR, CATEGORY_OTHER,
]

const SOURCE_TABLE = '中国疾控中心营养与健康所《中国食物成分表（标准版）》血糖生成指数附表（259 种食物）'
const SOURCE_STANDARD = '中国营养学会 T/CNSS 018—2023《预包装食品血糖生成指数标示规范》'

const DISCLAIMER =
  'GI 是实验室测定的参考值，同种食物会因品种、做法和测定批次不同而有差异；' +
  '个体餐后反应也不同，本表只用于选择参考，不用于诊断或替代医嘱。' +
  '低 GI 不等于低热量，仍要看份量与搭配。'

function food(
  id: string,
  name: string,
  category: string,
  gi: number,
  note = '',
  ...aliases: string[]
): GlycemicFood {
  return GlycemicFood(id, name, category, gi, note, aliases)
}

/**
 * 常见食物 GI 参考表（本地静态数据，不联网、不调用模型）。
 *
 * 数值来源：中国疾控中心营养与健康所《中国食物成分表（标准版）》血糖生成指数附表
 * （259 种食物，2000 多名志愿者试食；最初发表于《中国食物成分表 2004》，2018 年更新）。
 * 同一食物在原表里可能有多个测定值（如白面包 75/88），这里保留一个常用值并在 note
 * 说明差异，不把参考值包装成精确常数。
 *
 * 使用边界：GI 是实验室均值，个体餐后反应受份量、搭配、烹调和个人代谢影响；
 * 它只用于「同类替换」的比较，不能当血糖预测，也不用于诊断。
 */
export const entries: GlycemicFood[] = [
  // 谷类主食
  food("rice_japonica", "大米饭（粳米，精米）", CATEGORY_GRAIN, 90.0, "", ...["白米饭", "米饭", "白饭", "粳米饭", "大米饭"]),
  food("rice_indica", "大米饭（籼米，精米）", CATEGORY_GRAIN, 82.0, "", ...["籼米饭", "丝苗米饭"]),
  food(
      "rice_brown", "大米饭（粳米，糙米）", CATEGORY_GRAIN, 78.0,
      "糙米保留麸皮，纤维和饱腹感更好，但 GI 仍可能偏高", "糙米饭", "糙米"
  ),
  food("congee_rice", "大米粥", CATEGORY_GRAIN, 69.0, "熬得越久越烂，GI 越高", "白粥", "稀饭", "米粥"),
  food("congee_glutinous", "大米糯米粥", CATEGORY_GRAIN, 65.0),
  food("congee_millet", "小米粥", CATEGORY_GRAIN, 60.0),
  food("congee_black", "黑米粥", CATEGORY_GRAIN, 42.0),
  food("rice_black", "黑米饭", CATEGORY_GRAIN, 55.0),
  food("rice_glutinous", "糯米饭", CATEGORY_GRAIN, 87.0),
  food("mantou", "馒头（精制小麦粉）", CATEGORY_GRAIN, 85.0, "", ...["白馒头", "馒头"]),
  food("mantou_whole", "馒头（全麦粉）", CATEGORY_GRAIN, 82.0, "", ...["全麦馒头"]),
  food("pancake", "烙饼", CATEGORY_GRAIN, 80.0),
  food("youtiao", "油条", CATEGORY_GRAIN, 75.0),
  food("noodle_thin", "面条（白细，煮）", CATEGORY_GRAIN, 41.0, "", ...["白面条"]),
  food("noodle_dried", "挂面（精制小麦粉）", CATEGORY_GRAIN, 55.0, "", ...["挂面", "面条"]),
  food("rice_noodle", "米粉", CATEGORY_GRAIN, 54.0),
  food("bread_white", "白面包", CATEGORY_GRAIN, 75.0, "同表另有 88 的测定批次，配方与加工影响很大"),
  food("bread_whole", "全麦面包", CATEGORY_GRAIN, 74.0, "", ...["全麦吐司"]),
  food("oats_porridge", "燕麦片粥", CATEGORY_GRAIN, 55.0, "", ...["燕麦粥"]),
  food("oats_instant", "即食燕麦粥", CATEGORY_GRAIN, 79.0, "即食产品常经预糊化，比需煮的燕麦片升糖快", "即食燕麦"),
  food("corn_sweet", "甜玉米（煮）", CATEGORY_GRAIN, 55.0, "", ...["甜玉米", "煮玉米", "玉米"]),
  food("cornmeal", "玉米面（粗粉，煮）", CATEGORY_GRAIN, 68.0, "", ...["玉米面", "玉米糊"]),
  food("buckwheat_noodle", "荞麦面条", CATEGORY_GRAIN, 59.0),
  food("soda_cracker", "苏打饼干", CATEGORY_GRAIN, 72.0),
  food("popcorn", "爆玉米花", CATEGORY_GRAIN, 55.0, "", ...["爆米花"]),

  // 薯类
  food("potato_boiled", "马铃薯（煮）", CATEGORY_TUBER, 66.0, "", ...["土豆", "水煮土豆", "马铃薯"]),
  food("potato_steamed", "马铃薯（蒸）", CATEGORY_TUBER, 65.0, "", ...["蒸土豆"]),
  food("potato_mashed", "马铃薯泥", CATEGORY_TUBER, 87.0, "打泥后淀粉更易消化，比整块蒸土豆升糖快", "土豆泥"),
  food("potato_baked", "马铃薯（烤）", CATEGORY_TUBER, 60.0, "", ...["烤土豆"]),
  food("sweet_potato_red", "甘薯（红，煮）", CATEGORY_TUBER, 77.0, "", ...["红薯", "地瓜", "红苕"]),
  food("sweet_potato", "甘薯（山芋）", CATEGORY_TUBER, 54.0, "", ...["山芋", "白薯"]),
  food("fries", "炸薯条", CATEGORY_TUBER, 60.0, "油脂会拖慢消化，GI 不算最高，但热量高", "薯条"),
  food("bean_threads", "粉丝汤（豌豆）", CATEGORY_TUBER, 32.0, "", ...["粉丝", "豌豆粉丝"]),

  // 豆类
  food("soybean", "黄豆（浸泡）", CATEGORY_BEAN, 18.0, "", ...["黄豆", "大豆"]),
  food("tofu", "豆腐（炖）", CATEGORY_BEAN, 32.0, "", ...["豆腐"]),
  food("tofu_dry", "豆腐干", CATEGORY_BEAN, 24.0, "", ...["豆干", "香干"]),
  food("mung_bean", "绿豆", CATEGORY_BEAN, 27.0),
  food("green_beans", "四季豆", CATEGORY_BEAN, 27.0, "", ...["豆角"]),
  food("lentil", "扁豆", CATEGORY_BEAN, 38.0),
  food("chickpea", "鹰嘴豆", CATEGORY_BEAN, 33.0),
  food("peas", "豌豆", CATEGORY_BEAN, 42.0),

  // 蔬菜
  food("pumpkin", "南瓜", CATEGORY_VEG, 75.0),
  food("carrot", "胡萝卜", CATEGORY_VEG, 71.0, "同表「煮胡萝卜」为 39，做法与测定差异很大"),
  food("carrot_boiled", "胡萝卜（煮）", CATEGORY_VEG, 39.0, "", ...["煮胡萝卜"]),
  food("yam", "山药", CATEGORY_VEG, 51.0),
  food("taro", "芋头（蒸）", CATEGORY_VEG, 48.0, "", ...["芋头"]),
  food("spinach", "菠菜", CATEGORY_VEG, 15.0, "芦笋的测定值同为 15"),

  // 水果
  food("apple", "苹果", CATEGORY_FRUIT, 36.0),
  food("pear", "梨", CATEGORY_FRUIT, 36.0),
  food("peach", "桃", CATEGORY_FRUIT, 28.0),
  food("banana", "香蕉", CATEGORY_FRUIT, 52.0, "越熟越甜，GI 也会更高"),
  food("grape", "葡萄", CATEGORY_FRUIT, 43.0),
  food("watermelon", "西瓜", CATEGORY_FRUIT, 72.0),
  food("hami_melon", "哈密瓜", CATEGORY_FRUIT, 70.0, "70 属于中 GI 的上限"),
  food("kiwi", "猕猴桃", CATEGORY_FRUIT, 52.0),
  food("mango", "芒果", CATEGORY_FRUIT, 55.0),
  food("pineapple", "菠萝", CATEGORY_FRUIT, 66.0),
  food("raisin", "葡萄干", CATEGORY_FRUIT, 64.0),

  // 坚果
  food("peanut", "花生", CATEGORY_NUT, 14.0),
  food("cashew", "腰果", CATEGORY_NUT, 25.0),

  // 乳类与甜品
  food("milk", "牛奶", CATEGORY_DAIRY, 27.6, "", ...["纯牛奶", "全脂牛奶"]),
  food("yogurt_sweet", "酸奶（加糖）", CATEGORY_DAIRY, 48.0, "无糖酸奶通常更低", "酸奶", "加糖酸奶"),
  food("ice_cream", "冰淇淋", CATEGORY_DAIRY, 51.0, "", ...["雪糕"]),

  // 饮料
  food("apple_juice", "苹果汁", CATEGORY_DRINK, 41.0),
  food("orange_juice", "橙汁（纯果汁）", CATEGORY_DRINK, 50.0, "", ...["橙汁"]),
  food("cola", "可乐", CATEGORY_DRINK, 40.0, "GI 不高，但一瓶糖多、吸收快，仍不宜多喝"),
  food("fanta", "芬达", CATEGORY_DRINK, 68.0),

  // 混合餐
  food("dumpling", "饺子（三鲜）", CATEGORY_MIXED, 28.0, "", ...["饺子", "水饺"]),
  food("baozi", "包子（芹菜猪肉）", CATEGORY_MIXED, 39.0, "", ...["包子", "肉包"]),
  food("beef_noodle", "牛肉面", CATEGORY_MIXED, 89.0),
  food("rice_fish", "米饭+鱼", CATEGORY_MIXED, 37.0, "同餐的蛋白质和蔬菜会拖慢消化", "米饭配鱼"),
  food("rice_pork", "米饭+红烧猪肉", CATEGORY_MIXED, 73.0, "", ...["红烧肉盖饭"]),
  food("rice_veg_pork", "米饭+芹菜炒猪肉", CATEGORY_MIXED, 57.0),

  // 糖与蜂蜜
  food("sucrose", "蔗糖", CATEGORY_SUGAR, 65.0, "", ...["白糖", "白砂糖"]),
  food("honey", "蜂蜜", CATEGORY_SUGAR, 73.0),
  food("fructose", "果糖", CATEGORY_SUGAR, 23.0)
]

/** AI 联网补查后写入本地的条目；每次全量替换并重建索引。 */
let extras: GlycemicFood[] = []

let indexById: Map<string, GlycemicFood> = new Map()
let exact: Map<string, GlycemicFood> = new Map()

/**
 * 名称匹配用的长词优先表：餐食里常写成「清炒菠菜」「蒸红薯」「一碗白米饭」，
 * 用包含匹配即可命中；按长度降序保证「米饭+鱼」优先于「米饭」、「土豆泥」优先于「土豆」。
 */
let needles: Array<[string, GlycemicFood]> = []

function rebuild(): void {
  const merged = entries.concat(extras)
  indexById = new Map(merged.map((f) => [f.id, f]))
  exact = new Map()
  for (const f of merged) {
    exact.set(f.name.trim(), f)
    for (const alias of f.aliases) exact.set(alias.trim(), f)
  }
  needles = merged
    .flatMap((f) => f.aliases.concat(f.name).map((n): [string, GlycemicFood] => [n.trim(), f]))
    .filter(([needle]) => needle.length >= 2)
    .sort((a, b) => b[0].length - a[0].length || (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
}

rebuild()

/**
 * 常用度权重：日常最常查的几样排前面，其余按 GI 升序。
 * 用 id 而不是名称，避免改名时漏改排序。
 */
const popular: Record<string, number> = {
  rice_japonica: 3, mantou: 3, congee_rice: 3, noodle_thin: 3,
  apple: 3, banana: 3, milk: 3,
  rice_indica: 2, bread_white: 2, bread_whole: 2, oats_porridge: 2,
  potato_steamed: 2, sweet_potato_red: 2, tofu: 2, watermelon: 2,
  cola: 2, dumpling: 2, yogurt_sweet: 2,
  rice_glutinous: 1, noodle_dried: 1, corn_sweet: 1, grape: 1,
  orange_juice: 1, soda_cracker: 1, peanut: 1, sweet_potato: 1,
}

function sortForDisplay(foods: GlycemicFood[]): GlycemicFood[] {
  return foods.slice().sort(
    (a, b) =>
      (popular[b.id] ?? 0) - (popular[a.id] ?? 0) ||
      a.gi - b.gi ||
      (a.name < b.name ? -1 : a.name > b.name ? 1 : 0),
  )
}

export const GlycemicIndex = {
  CATEGORY_GRAIN,
  CATEGORY_TUBER,
  CATEGORY_BEAN,
  CATEGORY_VEG,
  CATEGORY_FRUIT,
  CATEGORY_NUT,
  CATEGORY_DAIRY,
  CATEGORY_DRINK,
  CATEGORY_MIXED,
  CATEGORY_SUGAR,
  CATEGORY_OTHER,

  categories,
  SOURCE_TABLE,
  SOURCE_STANDARD,
  DISCLAIMER,

  /** 全部内置条目（未排序，界面按需分组/排序）。 */
  entries,

  /** 内置条目 + 本地补充条目。 */
  all(): GlycemicFood[] {
    return entries.concat(extras)
  },

  /**
   * 载入本地补充条目（启动时从 custom_gi 表读，AI 补查成功后立即调用）。
   * 同 id 或同名以补充条目为准，避免内置表更新后出现两条同名不同值。
   */
  setExtras(extra: GlycemicFood[]): void {
    const builtInIds = new Set(entries.map((f) => f.id))
    // 内置条目的名称与别名都占位，避免 AI 补充的「米饭」把「大米饭」覆盖成另一个数值
    const reserved = new Set(
      entries.flatMap((f) => [f.name, ...f.aliases]).map((n) => n.trim()),
    )
    extras = extra.filter((f) => !builtInIds.has(f.id) && !reserved.has(f.name.trim()))
    rebuild()
  },

  byId(id: string): GlycemicFood | null {
    return indexById.get(id) ?? null
  },

  /**
   * 把餐食里的食物名对到具体表项；对不上返回 null（不猜数值）。
   * 只做「完整名称/别名优先，再长词包含」的保守匹配，避免把「八宝粥」错认成「大米粥」以外的条目。
   */
  find(name: string): GlycemicFood | null {
    const n = name.trim()
    if (n === '') return null
    const hit = exact.get(n)
    if (hit) return hit
    for (const [needle, f] of needles) {
      if (n.includes(needle)) return f
    }
    return null
  },

  /** 展示排序：常用食物在前，同类里再按 GI 从低到高。 */
  sortForDisplay(foods: GlycemicFood[]): GlycemicFood[] {
    return sortForDisplay(foods)
  },

  /** 按关键词搜索名称、别名、分类与备注；空查询返回全部（常用在前）。 */
  search(query: string): GlycemicFood[] {
    const q = query.trim()
    const source = entries.concat(extras)
    if (q === '') return sortForDisplay(source)
    const lower = q.toLowerCase()
    const matched = source.filter(
      (f) =>
        f.name.toLowerCase().includes(lower) ||
        f.category.toLowerCase().includes(lower) ||
        f.note.toLowerCase().includes(lower) ||
        f.aliases.some((alias) => alias.toLowerCase().includes(lower)),
    )
    return sortForDisplay(matched)
  },

  byCategory(category: string): GlycemicFood[] {
    return sortForDisplay(entries.concat(extras).filter((f) => f.category === category))
  },

  /** 数值展示：27.6 保留一位，其余整数不显示小数点。 */
  formatGi(gi: number): string {
    return gi % 1.0 === 0.0 ? String(gi) : gi.toFixed(1)
  },

  /** 返回食物本地实拍缩略图路径：9 项复用蔬菜图库，67 项走 /foods/，AI 补充条目走通用兜底图。 */
  imageUrl(foodOrId: GlycemicFood | string): string {
    const id = typeof foodOrId === 'string' ? foodOrId : foodOrId.id
    const vegId = GI_VEG_IMAGE_REUSE[id]
    if (vegId !== undefined) return `/vegetables/${vegId}.jpg`
    if (BUILTIN_IDS.has(id)) return `/foods/${id}.jpg`
    return '/foods/custom_default.jpg'
  },
}

const BUILTIN_IDS = new Set(entries.map((f) => f.id))

const GI_VEG_IMAGE_REUSE: Record<string, string> = {
  corn_sweet: 'sweet_corn',
  potato_steamed: 'potato',
  sweet_potato_red: 'sweet_potato',
  green_beans: 'green_beans',
  pumpkin: 'pumpkin',
  carrot: 'carrot',
  yam: 'yam',
  taro: 'taro',
  spinach: 'spinach',
}

/**
 * 单个食物的替换/搭配建议。
 *
 * 只按「品类 + 分级」给通用做法，不针对个人血糖、不涉及份量计算；
 * 目的是让用户知道同类里怎么换、这一餐怎么搭，而不是给一个「能不能吃」的结论。
 */
export const GlycemicAdvice = {
  swap(food: GlycemicFood): string {
    switch (food.category) {
      case GlycemicIndex.CATEGORY_GRAIN:
        switch (food.grade) {
          case GlycemicGrade.HIGH:
            return '主食换一部分糙米、燕麦或杂豆；粥别熬太烂，饭别太软。'
          case GlycemicGrade.MEDIUM:
            return '掺一半粗粮，或配一份蛋白质和蔬菜一起吃。'
          case GlycemicGrade.LOW:
            return '本身不高，注意份量，别单独当一顿。'
        }
        break
      case GlycemicIndex.CATEGORY_TUBER:
        return food.grade === GlycemicGrade.HIGH
          ? '改整块蒸煮，别打泥、别炸；放凉一点再吃更稳。'
          : '整块带皮蒸或煮，别打成泥。'
      case GlycemicIndex.CATEGORY_FRUIT:
        return food.grade === GlycemicGrade.HIGH
          ? '一次少吃一点，别榨汁；配坚果或酸奶一起吃。'
          : '吃整果、别榨汁，份量照常。'
      case GlycemicIndex.CATEGORY_DRINK:
        return '换成水或无糖茶；果汁、汽水都不解渴还升糖。'
      case GlycemicIndex.CATEGORY_SUGAR:
        return '当调味少量用，别整勺冲着喝。'
      case GlycemicIndex.CATEGORY_MIXED:
        return food.grade === GlycemicGrade.HIGH
          ? '米饭少盛一点，先吃菜和蛋白。'
          : '这样搭配比单吃主食稳，注意总量。'
      case GlycemicIndex.CATEGORY_DAIRY:
        return food.grade === GlycemicGrade.HIGH
          ? '选无糖酸奶，注意份量，别额外加糖。'
          : '本身不高，别额外加糖。'
      case GlycemicIndex.CATEGORY_BEAN:
      case GlycemicIndex.CATEGORY_NUT:
        return '本身偏低，注意总量即可。'
      default:
        return food.grade === GlycemicGrade.HIGH
          ? '同类里换低 GI 的，或减半份量、配蔬菜蛋白。'
          : '注意份量，搭配蔬菜和蛋白质。'
    }
    return ''
  },
}
