/* [INPUT]: 依赖 ../engine/MealNutritionEstimator 的 CookingMethod、../engine/MealLog 的 FoodNutrition 与 ./MiniJson */
/* [OUTPUT]: 导出 MealFoodItem/MealVisionResult 接口与工厂、MealFoodTags、MealCategories、MealVision（SYSTEM_PROMPT、TEXT_SYSTEM_PROMPT、parse） */
/* [POS]: core/ai 的餐食照片/文字识别提示词与 JSON 解析，对应 Android app/ai/MealVision.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { CookingMethod } from '../engine/MealNutritionEstimator'
import { FoodNutrition } from '../engine/MealLog'
import { MiniJson } from './MiniJson'

/**
 * 餐食里一项被识别到的食物：名称 + 分类 + 属性标签 + 估算克数/烹饪方式/营养参考。
 * 数值字段均可空，缺省时由本地 MealNutritionEstimator 结合本地食物表补全与校准。
 */
export interface MealFoodItem {
  name: string
  /** 粗分类，取值见 MealCategories.ALL。 */
  category: string
  confidence: number
  evidence: string
  /** 仅瓶装水/瓶装饮料可见容量时填写（毫升），其余为 null。 */
  volumeMl: number | null
  /** 做法/加工方式等属性标签（取值见 MealFoodTags.ALL），用于膳食结构评估。 */
  tags: string[]
  /** AI 结合餐具/参照物估算的克数（1..2000），可空。 */
  grams: number | null
  /** 烹饪方式 key，可空。 */
  cooking: string | null
  /** AI 对该份估算的营养参考，进入本地引擎与食物表交叉校验。 */
  aiNutrition: FoodNutrition | null
  /** 照片里能读到营养成分表时为 label，其余为空。 */
  nutritionBasis: string
}

export interface MealFoodItemInit {
  name: string
  category: string
  confidence: number
  evidence?: string
  volumeMl?: number | null
  tags?: string[]
  grams?: number | null
  cooking?: string | null
  aiNutrition?: FoodNutrition | null
  nutritionBasis?: string
}

export function MealFoodItem(init: MealFoodItemInit): MealFoodItem {
  return {
    name: init.name,
    category: init.category,
    confidence: init.confidence,
    evidence: init.evidence ?? '',
    volumeMl: init.volumeMl ?? null,
    tags: init.tags ?? [],
    grams: init.grams ?? null,
    cooking: init.cooking ?? null,
    aiNutrition: init.aiNutrition ?? null,
    nutritionBasis: init.nutritionBasis ?? ''
  }
}

/**
 * 识别模型可以给出的食物属性标签，与 engine 的 FoodTag 一一对应（用小写 key）。
 * 限定白名单，避免模型自由发挥出无法识别的标签。
 */
const WHOLE_GRAIN = 'whole_grain'
const REFINED_GRAIN = 'refined_grain'
const POTATO = 'potato'
const DARK_VEG = 'dark_veg'
const VEG = 'veg'
const FRUIT = 'fruit'
const DAIRY = 'dairy'
const SOY = 'soy'
const NUTS = 'nuts'
const EGG = 'egg'
const FISH = 'fish'
const POULTRY = 'poultry'
const RED_MEAT = 'red_meat'
const PROCESSED_MEAT = 'processed_meat'
const FRIED = 'fried'
const PICKLED_SALTED = 'pickled_salted'
const SUGARY_DRINK = 'sugary_drink'
const DESSERT = 'dessert'
/** 清水类饮品（白开水/淡茶/蜂蜜水等），仅用于计入水分，不参与膳食结构维度。 */
const HYDRATING = 'hydrating'

const TAGS_ALL = new Set([
  WHOLE_GRAIN, REFINED_GRAIN, POTATO, DARK_VEG, VEG, FRUIT, DAIRY, SOY, NUTS,
  EGG, FISH, POULTRY, RED_MEAT, PROCESSED_MEAT, FRIED, PICKLED_SALTED, SUGARY_DRINK, DESSERT,
  HYDRATING
])

/** 值得在界面上额外提示的标签（做法/加工/全谷等），避免把「蛋/蔬菜」这类显而易见的信息也堆出来。 */
const TAGS_HIGHLIGHT = new Set([FRIED, PICKLED_SALTED, PROCESSED_MEAT, SUGARY_DRINK, DESSERT, WHOLE_GRAIN])

function tagLabel(key: string): string {
  switch (key) {
    case WHOLE_GRAIN:
      return '全谷粗粮'
    case REFINED_GRAIN:
      return '精制米面'
    case POTATO:
      return '薯类'
    case DARK_VEG:
      return '深色蔬菜'
    case VEG:
      return '蔬菜'
    case FRUIT:
      return '水果'
    case DAIRY:
      return '奶类'
    case SOY:
      return '大豆制品'
    case NUTS:
      return '坚果'
    case EGG:
      return '蛋'
    case FISH:
      return '鱼虾水产'
    case POULTRY:
      return '禽肉'
    case RED_MEAT:
      return '红肉'
    case PROCESSED_MEAT:
      return '加工肉'
    case FRIED:
      return '油炸/煎炸'
    case PICKLED_SALTED:
      return '腌制/偏咸'
    case SUGARY_DRINK:
      return '含糖饮料'
    case DESSERT:
      return '甜点'
    case HYDRATING:
      return '计作饮水'
    default:
      return key
  }
}

export const MealFoodTags = {
  WHOLE_GRAIN,
  REFINED_GRAIN,
  POTATO,
  DARK_VEG,
  VEG,
  FRUIT,
  DAIRY,
  SOY,
  NUTS,
  EGG,
  FISH,
  POULTRY,
  RED_MEAT,
  PROCESSED_MEAT,
  FRIED,
  PICKLED_SALTED,
  SUGARY_DRINK,
  DESSERT,
  HYDRATING,
  ALL: TAGS_ALL,

  /** 归一：小写、去空白，只保留白名单内的标签。 */
  normalize(raw: string | null | undefined): string | null {
    const t = (raw ?? '').trim().toLowerCase()
    return TAGS_ALL.has(t) ? t : null
  },

  HIGHLIGHT: TAGS_HIGHLIGHT,

  label: tagLabel,

  /** 只保留值得提示的标签并转成中文，供界面展示。 */
  highlights(tags: Iterable<string>): string[] {
    return Array.from(tags).filter((it) => TAGS_HIGHLIGHT.has(it)).map(tagLabel)
  }
}

/** 一次识别同时返回食物清单（含份量与营养参考）和整餐评价。 */
export interface MealVisionResult {
  items: MealFoodItem[]
  review: string
  notes: string
}

export function MealVisionResult(init: { items: MealFoodItem[]; review?: string; notes?: string }): MealVisionResult {
  return { items: init.items, review: init.review ?? '', notes: init.notes ?? '' }
}

/** 餐食记录的粗分类。只做「主食 / 蛋白质 / 蔬菜 / 水果 / 奶类 / 零食甜点 / 其他」七类。 */
const STAPLE = '主食'
const PROTEIN = '蛋白质'
const VEGETABLE = '蔬菜'
const FRUIT_CAT = '水果'
/** 牛奶、酸奶、奶酪等；旧数据「奶饮」也会归一到这里。 */
const DAIRY_CAT = '奶类'
const SNACK = '零食甜点'
const OTHER = '其他'

const CATEGORY_ALL = [STAPLE, PROTEIN, VEGETABLE, FRUIT_CAT, DAIRY_CAT, SNACK, OTHER]

const SNACK_HINTS = ['零食', '甜', '糖', '蛋糕', '饼干', '薯片', '坚果', '巧克', '点心', '奶茶', '果汁', '可乐', '汽水', '饮料']
const DAIRY_HINTS = ['牛奶', '酸奶', '奶酪', '芝士', '奶类', '纯奶', '豆浆']
const FRUIT_HINTS = ['水果', '苹果', '香蕉', '橙', '葡萄', '西瓜', '梨', '桃', '莓', '柚', '橘', '荔枝', '芒果']
const VEG_HINTS = ['蔬', '菜', '菌', '菇', '西兰花', '萝卜', '茄']
const PROTEIN_HINTS = ['肉', '蛋', '鱼', '虾', '豆', '鸡', '牛', '猪', '蟹', '贝', '蛋白']
const STAPLE_HINTS = ['米', '面', '饭', '馒', '粥', '粉', '薯', '玉米', '面包', '饼', '燕麦', '麦', '主']

function categoryNormalize(raw: string | null | undefined): string {
  const t = (raw ?? '').trim()
  if (CATEGORY_ALL.includes(t)) return t
  if (t === '奶饮') return DAIRY_CAT
  if (t === '') return OTHER
  if (SNACK_HINTS.some((it) => t.includes(it))) return SNACK
  if (DAIRY_HINTS.some((it) => t.includes(it)) || t === '奶') return DAIRY_CAT
  if (FRUIT_HINTS.some((it) => t.includes(it))) return FRUIT_CAT
  if (VEG_HINTS.some((it) => t.includes(it))) return VEGETABLE
  if (PROTEIN_HINTS.some((it) => t.includes(it))) return PROTEIN
  if (STAPLE_HINTS.some((it) => t.includes(it))) return STAPLE
  return OTHER
}

export const MealCategories = {
  STAPLE,
  PROTEIN,
  VEGETABLE,
  FRUIT: FRUIT_CAT,
  DAIRY: DAIRY_CAT,
  /** @deprecated 旧名，等同 DAIRY；保留常量以免历史引用编译失败。 */
  DAIRY_DRINK: DAIRY_CAT,
  SNACK,
  OTHER,
  ALL: CATEGORY_ALL,

  /** 把模型返回的分类归一到 ALL 之一；无法判断时归为「其他」。 */
  normalize: categoryNormalize,

  /** 按 ALL 顺序排好的、确实出现过的分类，供界面稳定展示。 */
  orderedPresent(categories: Iterable<string>): string[] {
    const set = new Set(categories)
    return CATEGORY_ALL.filter((it) => set.has(it))
  }
}

/**
 * 餐食识别：一次调用返回「食物名称 + 分类 + 参照物估算克数 + 烹饪方式 + 宏量参考 + 整餐评价」。
 * 估算值随后会送入 MealNutritionEstimator 与本地食物成分表交叉校准。
 */
const USER_TEXT = '识别图片中可见的餐食，结合餐具参照物估算克数与烹饪方式，按约定 JSON 输出食物清单和整餐评价。'

const ROOT_KEYS = new Set(['items', 'review', 'notes'])
const ITEM_KEYS = new Set([
  'name', 'category', 'confidence', 'evidence', 'volume_ml', 'tags',
  'grams', 'cooking', 'kcal', 'protein_g', 'fat_g', 'carb_g', 'carbs_g', 'fiber_g', 'sodium_mg',
  'nutrition_basis'
])

const SYSTEM_PROMPT = `
你是餐食照片识别与营养估算助手。识别图片中可见的食物，借助餐具参照物估算合理克数、烹饪方式与该份宏量营养，并给出温和具体的整餐评价。

只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "番茄炒蛋",
      "category": "蛋白质",
      "confidence": 0.9,
      "evidence": "中等餐盘约大半盘，鸡蛋约2个配番茄",
      "volume_ml": null,
      "tags": ["egg", "dark_veg"],
      "grams": 200,
      "cooking": "stir_fry",
      "kcal": 240,
      "protein_g": 13.5,
      "fat_g": 15.0,
      "carb_g": 11.0,
      "fiber_g": 1.8,
      "sodium_mg": 520
    },
    {
      "name": "米饭",
      "category": "主食",
      "confidence": 0.95,
      "evidence": "标准饭碗约八分满",
      "volume_ml": null,
      "tags": ["refined_grain"],
      "grams": 150,
      "cooking": "steamed",
      "kcal": 174,
      "protein_g": 3.9,
      "fat_g": 0.5,
      "carb_g": 38.8,
      "fiber_g": 0.5,
      "sodium_mg": 3
    }
  ],
  "review": "这一餐有蛋白质和深色蔬菜，结构比较均衡，油盐看着不算重。",
  "notes": ""
}


规则：
- 根对象必须包含 items 数组、review 字符串、notes 字符串。
- 每项必须包含 name、category、confidence、evidence；volume_ml 可选，只在能看清瓶/杯容量时填清水类饮品的毫升数，其余一律 null。
- category 只能从这七类里选一个：主食、蛋白质、蔬菜、水果、奶类、零食甜点、其他。拿不准就填「其他」。
- name 用日常叫法，尽量具体（如「番茄炒蛋」「白米饭」「清炒西兰花」），不要猜品牌。
- 能看出主要食材的复合菜（如青椒肉丝、牛肉面），拆成 2–4 个主要食材项分别输出（如「青椒」「肉丝」「面条」「牛肉」），同一食材不要重复出现；若为融合度很高的常见家常菜（如番茄炒蛋），可保留整道菜并在 evidence 中写出可见份量依据。
- 混合饮品和调配饮料按可见或名称中的主要食材拆开分析，不要只留一个饮料名。例如「姜黄柠檬饮」拆成「姜黄」和「柠檬」，各自估算这一份里的克数与营养；水只作基底，不单列。看不清或叫不出的成分不要编，留在 notes。
- 克数与营养估算（尽量准确、严守能量自洽）：
  1) 结合碗/盘/筷子/勺子/外卖盒等参照物，先估出合理的 edible grams（可食部克数，如一标准碗米饭≈150g、一个水煮蛋≈50g、一掌心肉≈100g）；纯水填 null。
  2) cooking 从 steamed(生吃/蒸煮) / stir_fry(常规炒) / braised(红烧/重油酱烧/水煮) / fried(油炸) 中选一个，不明确可填 null。
  3) kcal、protein_g、fat_g、carb_g、fiber_g、sodium_mg 填写该项这一份的估算值，满足 kcal ≈ 4*protein_g + 9*fat_g + 4*carb_g，炒菜/外卖菜请把实际烹调用油算进 fat_g。实在无法判断时可填 null，不要瞎编。
  4) 照片里能读到该食物包装或标签上的营养成分表时，按所吃份量直接抄表，nutrition_basis 填 label。看不清、没有表，或只是普通餐食时填 estimate，不要把估算写成 label。
- tags 是可选数组，只能从白名单 key 里选：whole_grain refined_grain potato dark_veg veg fruit dairy soy nuts egg fish poultry red_meat processed_meat fried pickled_salted sugary_drink dessert hydrating(清水类饮品，可计入水分)。判断不了留空数组。
- review 用 1–2 句中文，给出温和具体的整餐评价：结构是否均衡、油盐/蛋白/蔬果亮点与提醒，不制造热量焦虑，不做疾病诊断。
- 水或饮品同样作为一项输出：白开水、瓶装水、淡茶、蜂蜜水、柠檬水等清水基质饮品 category 填「其他」并加 hydrating；蜂蜜水等带糖另加 sugary_drink。牛奶/酸奶填「奶类」，不加 hydrating。奶茶、果汁、汽水、咖啡、汤、粥不算清水类，不加 hydrating。能看清容量时填 volume_ml。
- evidence 简短写明视觉/份量依据；notes 只说明整体识别限制，没有则为空字符串。
- 图片中没有可辨认食物时输出 {"items": [], "review": "", "notes": "没有识别到可辨认的食物"}。`

/** 纯文字记录餐食时使用：用户用文字描述，不涉及图片。JSON 结构与解析规则与照片识别一致。 */
const TEXT_SYSTEM_PROMPT = `
你是餐食记录与营养估算助手。用户会用文字描述刚吃或喝的东西，请据此拆分食物项、估算合理克数与营养参考，并给出温和具体的整餐评价。

只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "番茄炒蛋",
      "category": "蛋白质",
      "confidence": 0.9,
      "evidence": "中等餐盘约大半盘，鸡蛋约2个配番茄",
      "volume_ml": null,
      "tags": ["egg", "dark_veg"],
      "grams": 200,
      "cooking": "stir_fry",
      "kcal": 240,
      "protein_g": 13.5,
      "fat_g": 15.0,
      "carb_g": 11.0,
      "fiber_g": 1.8,
      "sodium_mg": 520
    },
    {
      "name": "米饭",
      "category": "主食",
      "confidence": 0.95,
      "evidence": "标准饭碗约八分满",
      "volume_ml": null,
      "tags": ["refined_grain"],
      "grams": 150,
      "cooking": "steamed",
      "kcal": 174,
      "protein_g": 3.9,
      "fat_g": 0.5,
      "carb_g": 38.8,
      "fiber_g": 0.5,
      "sodium_mg": 3
    }
  ],
  "review": "这一餐有蛋白质和深色蔬菜，结构比较均衡，油盐看着不算重。",
  "notes": ""
}

规则：
- 根对象必须包含 items 数组、review 字符串、notes 字符串。
- 每项必须包含 name、category、confidence、evidence；volume_ml 可选，只在能看清瓶/杯容量时填清水类饮品的毫升数，其余一律 null。
- category 只能从这七类里选一个：主食、蛋白质、蔬菜、水果、奶类、零食甜点、其他。拿不准就填「其他」。
- name 用日常叫法，尽量具体（如「番茄炒蛋」「白米饭」「清炒西兰花」），不要猜品牌。
- 能看出主要食材的复合菜（如青椒肉丝、牛肉面），拆成 2–4 个主要食材项分别输出（如「青椒」「肉丝」「面条」「牛肉」），同一食材不要重复出现；若为融合度很高的常见家常菜（如番茄炒蛋），可保留整道菜并在 evidence 中写出可见份量依据。
- 混合饮品和调配饮料按可见或名称中的主要食材拆开分析，不要只留一个饮料名。例如「姜黄柠檬饮」拆成「姜黄」和「柠檬」，各自估算这一份里的克数与营养；水只作基底，不单列。看不清或叫不出的成分不要编，留在 notes。
- 克数与营养估算（尽量准确、严守能量自洽）：
  1) 结合碗/盘/筷子/勺子/外卖盒等参照物，先估出合理的 edible grams（可食部克数，如一标准碗米饭≈150g、一个水煮蛋≈50g、一掌心肉≈100g）；纯水填 null。
  2) cooking 从 steamed(生吃/蒸煮) / stir_fry(常规炒) / braised(红烧/重油酱烧/水煮) / fried(油炸) 中选一个，不明确可填 null。
  3) kcal、protein_g、fat_g、carb_g、fiber_g、sodium_mg 填写该项这一份的估算值，满足 kcal ≈ 4*protein_g + 9*fat_g + 4*carb_g，炒菜/外卖菜请把实际烹调用油算进 fat_g。实在无法判断时可填 null，不要瞎编。
  4) 照片里能读到该食物包装或标签上的营养成分表时，按所吃份量直接抄表，nutrition_basis 填 label。看不清、没有表，或只是普通餐食时填 estimate，不要把估算写成 label。
- tags 是可选数组，只能从白名单 key 里选：whole_grain refined_grain potato dark_veg veg fruit dairy soy nuts egg fish poultry red_meat processed_meat fried pickled_salted sugary_drink dessert hydrating(清水类饮品，可计入水分)。判断不了留空数组。
- review 用 1–2 句中文，给出温和具体的整餐评价：结构是否均衡、油盐/蛋白/蔬果亮点与提醒，不制造热量焦虑，不做疾病诊断。
- 水或饮品同样作为一项输出：白开水、瓶装水、淡茶、蜂蜜水、柠檬水等清水基质饮品 category 填「其他」并加 hydrating；蜂蜜水等带糖另加 sugary_drink。牛奶/酸奶填「奶类」，不加 hydrating。奶茶、果汁、汽水、咖啡、汤、粥不算清水类，不加 hydrating。能看清容量时填 volume_ml。
- evidence 简短写明视觉/份量依据；notes 只说明整体识别限制，没有则为空字符串。
- 描述里没有可识别的食物或饮品时输出 {"items": [], "review": "", "notes": "没有识别到可描述的食物"}。`

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

/** Returns null for invalid JSON or an invalid root; malformed food entries are excluded. */
function parse(text: string): MealVisionResult | null {
  if (text.trim() === '') return null
  const json = extractJson(text)
  if (json === null) return null
  let parsed: unknown
  try {
    parsed = MiniJson.parse(json)
  } catch {
    return null
  }
  const root = asObject(parsed)
  if (root === null) return null
  if (Object.keys(root).some((k) => !ROOT_KEYS.has(k))) return null
  const rawItems = root['items']
  if (!Array.isArray(rawItems)) return null
  const review = typeof root['review'] === 'string' ? root['review'].trim() : ''
  const notes = typeof root['notes'] === 'string' ? root['notes'].trim() : ''
  const items: MealFoodItem[] = []
  for (const v of rawItems) {
    const item = parseItem(v)
    if (item !== null) items.push(item)
  }
  return MealVisionResult({ items, review, notes })
}

function parseItem(value: unknown): MealFoodItem | null {
  const item = asObject(value)
  if (item === null) return null
  if (Object.keys(item).some((k) => !ITEM_KEYS.has(k))) return null
  const rawName = item['name']
  const name = typeof rawName === 'string' ? rawName.trim() : null
  if (name === null || name === '') return null
  const category = MealCategories.normalize(typeof item['category'] === 'string' ? item['category'] : null)
  let confidence: number
  if (item['confidence'] === null || item['confidence'] === undefined) {
    confidence = 1.0
  } else {
    const c = asFinite(item['confidence'])
    if (c === null || !(c >= 0 && c <= 1)) return null
    confidence = c
  }
  const evidence = typeof item['evidence'] === 'string' ? item['evidence'].trim() : ''
  const volumeRaw = parseNonNegative(item['volume_ml'], 5000.0)
  const volumeMl = volumeRaw === null ? null : Math.trunc(volumeRaw) >= 50 && Math.trunc(volumeRaw) <= 5000 ? Math.trunc(volumeRaw) : null
  const tags: string[] = []
  if (Array.isArray(item['tags'])) {
    for (const t of item['tags']) {
      const n = MealFoodTags.normalize(typeof t === 'string' ? t : null)
      if (n !== null && !tags.includes(n)) tags.push(n)
    }
  }
  const grams = parsePositive(item['grams'], 1.0, 2000.0)
  const cooking = CookingMethod.fromKey(typeof item['cooking'] === 'string' ? item['cooking'] : null)?.key ?? null
  const kcal = parseNonNegative(item['kcal'], 4000.0)
  const protein = parseNonNegative(item['protein_g'], 300.0)
  const fat = parseNonNegative(item['fat_g'], 300.0)
  const carb = parseNonNegative(item['carb_g'], 500.0) ?? parseNonNegative(item['carbs_g'], 500.0)
  const fiber = parseNonNegative(item['fiber_g'], 150.0)
  const sodium = parseNonNegative(item['sodium_mg'], 15000.0)
  const basis = typeof item['nutrition_basis'] === 'string' ? item['nutrition_basis'].trim().toLowerCase() : ''
  const nutritionBasis = basis === 'label' ? 'label' : ''
  const aiNutrition =
    kcal !== null || protein !== null || fat !== null || carb !== null
      ? new FoodNutrition(kcal ?? 0.0, protein ?? 0.0, fat ?? 0.0, carb ?? 0.0, fiber ?? 0.0, sodium ?? 0.0)
      : null
  return MealFoodItem({
    name,
    category,
    confidence,
    evidence,
    volumeMl,
    tags,
    grams,
    cooking,
    aiNutrition,
    nutritionBasis
  })
}

function parsePositive(raw: unknown, min: number, max: number): number | null {
  const v = asFinite(raw)
  return v !== null && v >= min && v <= max ? v : null
}

function parseNonNegative(raw: unknown, max: number): number | null {
  const v = asFinite(raw)
  return v !== null && v >= 0 && v <= max ? v : null
}

/** 模型有时把数字写成字符串；只接受有限数值。 */
function asFinite(raw: unknown): number | null {
  let value: number | null
  if (typeof raw === 'number') value = raw
  else if (typeof raw === 'string') value = raw.trim() === '' ? null : Number(raw.trim())
  else value = null
  if (value === null || !Number.isFinite(value)) return null
  return value
}

/** Extracts the first complete JSON object, matching the existing vision parser convention. */
function extractJson(text: string): string | null {
  const start = text.indexOf('{')
  if (start < 0) return null
  let depth = 0
  let inString = false
  let escaped = false
  for (let i = start; i < text.length; i++) {
    const c = text[i]
    if (inString) {
      if (escaped) escaped = false
      else if (c === '\\') escaped = true
      else if (c === '"') inString = false
    } else if (c === '"') {
      inString = true
    } else if (c === '{') {
      depth++
    } else if (c === '}') {
      depth--
      if (depth === 0) return text.slice(start, i + 1)
    }
  }
  return null
}

export const MealVision = {
  USER_TEXT,
  SYSTEM_PROMPT,
  TEXT_SYSTEM_PROMPT,
  parse
}
