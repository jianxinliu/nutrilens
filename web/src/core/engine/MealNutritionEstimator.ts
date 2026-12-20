import { FoodNutrition, MealFood, MealLog } from './MealLog'

/**
 * 估算来源分层：
 * - [PACKAGED_EXACT]：包装营养成分表（每 100g 精确值 × 克数），置信度最高；
 * - [LOCAL_TABLE_CALIBRATED]：模型识别出克数与烹饪系数，经本地食物成分表交叉校准；
 * - [AI_ESTIMATED]：本地库未命中，使用 AI 视觉/文字估算值（已通过能量-宏量自洽校验）；
 * - [LOCAL_DEFAULT]：模型未返回克数/营养，按本地食物表常见一份估算。
 */
export enum NutritionSource {
  PACKAGED_EXACT = 'PACKAGED_EXACT',
  LOCAL_TABLE_CALIBRATED = 'LOCAL_TABLE_CALIBRATED',
  AI_ESTIMATED = 'AI_ESTIMATED',
  LOCAL_DEFAULT = 'LOCAL_DEFAULT'
}

/** 营养估算区间与来源，用于「单值 + 诚实范围」展示。 */
export interface NutritionEstimate {
  grams: number
  nutrition: FoodNutrition
  kcalMin: number
  kcalMax: number
  source: NutritionSource
  note: string
}

/** 置信度简短标签（Kotlin `NutritionEstimate.confidenceLabel` getter 的对照）。 */
export function confidenceLabel(estimate: NutritionEstimate): string {
  switch (estimate.source) {
    case NutritionSource.PACKAGED_EXACT:
      return '包装精确'
    case NutritionSource.LOCAL_TABLE_CALIBRATED:
      return '表校准'
    case NutritionSource.AI_ESTIMATED:
      return 'AI 估算'
    case NutritionSource.LOCAL_DEFAULT:
      return '常份参考'
  }
}

/** 烹饪吸油/调料对热量与脂肪、钠的温和修正系数。 */
export interface CookingMethod {
  readonly key: string
  readonly label: string
  readonly extraFatPer100g: number
  readonly extraSodiumPer100g: number
}

const RAW_STEAMED: CookingMethod = {
  key: 'steamed',
  label: '生吃/蒸煮',
  extraFatPer100g: 0.0,
  extraSodiumPer100g: 0.0
}

const STIR_FRY: CookingMethod = {
  key: 'stir_fry',
  label: '常规炒菜',
  extraFatPer100g: 3.5,
  extraSodiumPer100g: 220.0
}

const BRAISED: CookingMethod = {
  key: 'braised',
  label: '红烧/重油酱烧',
  extraFatPer100g: 6.5,
  extraSodiumPer100g: 420.0
}

const DEEP_FRIED: CookingMethod = {
  key: 'fried',
  label: '油炸/裹粉炸',
  extraFatPer100g: 11.0,
  extraSodiumPer100g: 260.0
}

export const CookingMethod = {
  RAW_STEAMED,
  STIR_FRY,
  BRAISED,
  DEEP_FRIED,

  fromKey(raw: string | null | undefined): CookingMethod | null {
    switch (raw === null || raw === undefined ? null : raw.trim().toLowerCase()) {
      case 'raw':
      case 'steamed':
      case 'boiled':
      case '生吃':
      case '蒸':
      case '煮':
      case '白灼':
        return RAW_STEAMED
      case 'stir_fry':
      case 'sauteed':
      case '炒':
      case '清炒':
      case '小炒':
        return STIR_FRY
      case 'braised':
      case 'stewed':
      case '红烧':
      case '干锅':
      case '水煮':
      case '酱烧':
        return BRAISED
      case 'fried':
      case 'deep_fried':
      case '油炸':
      case '炸':
      case '酥炸':
        return DEEP_FRIED
      default:
        return null
    }
  },

  /** 根据食物名与标签兜底判断烹饪方式。 */
  infer(name: string, tags: ReadonlySet<string>): CookingMethod {
    if (tags.has('fried') || ['炸', '酥', '油条', '薯条', '天妇罗'].some((marker) => name.includes(marker))) {
      return DEEP_FRIED
    }
    if (
      ['红烧', '干锅', '水煮肉', '水煮鱼', '回锅', '糖醋', '宫保', '鱼香', '地三鲜', '锅包肉', '卤'].some((marker) =>
        name.includes(marker)
      )
    ) {
      return BRAISED
    }
    if (['炒', '爆', '溜', '煎', '焖'].some((marker) => name.includes(marker))) {
      return STIR_FRY
    }
    return RAW_STEAMED
  }
}

const COOKING_PREFIXES = [
  '蒜蓉清炒', '蒜蓉', '清炒', '白灼', '水煮', '清蒸', '凉拌', '手撕', '干煸', '爆炒', '小炒',
  '红烧', '香煎', '油煎', '生煎', '干煎', '炭烤', '烤', '蒸', '煮', '炒', '炖', '焖', '拌', '卤',
  '冰', '热', '温', '无糖', '低脂', '脱脂', '全脂', '鲜', '生', '熟'
]

const PREPARED_CATEGORIES: ReadonlySet<string> = new Set(['菜品', '快餐', '汤羹', '零食', '饮品', '早餐'])

const PREPARED_NAME_MARKERS = [
  '炒饭', '炒面', '炒粉', '炒米粉', '油条', '薯条', '薯片', '炸鸡', '方便面', '汉堡', '披萨',
  '红烧', '宫保', '鱼香', '麻婆', '水饺', '包子', '馄饨', '肠粉', '葱油饼', '手抓饼', '煎饼',
  '生煎', '锅贴', '烧麦', '韭菜盒', '春卷', '南瓜饼', '煲仔饭', '拉面', '刀削面', '热干面',
  '炸酱面', '阳春面', '意大利面', '小笼包', '凉拌', '清炒', '蒜蓉', '干煸', '干锅', '水煮',
  '回锅', '糖醋', '辣子', '口水鸡', '白切鸡', '啤酒鸭', '油焖', '酸菜鱼', '麻辣', '冒菜', '烤串',
  '肉夹馍', '黄焖鸡', '螺蛳粉', '酸辣粉', '煎蛋', '茶叶蛋', '三明治', '饭团', '烧饼', '饼干',
  '蛋糕', '月饼', '粽子', '面包', '吐司', '花卷', '火腿', '香肠', '培根', '午餐肉', '鱼丸',
  '鱼豆腐', '豆腐干', '香干', '素鸡', '油豆腐', '豆腐泡', '腐乳', '豆豉', '咸鸭蛋', '皮蛋'
]

/** 加工形态或跨品类衍生词：查询含这些词时，不能回退到不含它的基础原料（如「凤梨酥→梨」「黄豆芽→黄豆」）。 */
const FORM_SUFFIX_MARKERS = [
  '酥', '蛋糕', '饼干', '派', '条', '片', '脆', '糖果', '糖', '冰淇淋', '雪糕', '奶茶',
  '果汁', '饮料', '油', '酱', '汁', '芽', '苗', '叶', '皮', '壳', '糕', '干', '脯',
  '饺', '包', '卷', '饼', '面', '粉', '粥', '汤', '羹', '酒', '醋', '茶'
]

const ZERO_CAL_DRINK_MARKERS = [
  '白开水', '矿泉水', '纯净水', '苏打水', '气泡水', '美式', '黑咖啡', '黑咖', '意式浓缩',
  '无糖茶', '纯茶', '绿茶', '红茶', '乌龙茶', '普洱茶', '白茶', '花茶', '茉莉花茶', '菊花茶',
  '大麦茶', '荞麦茶', '决明子茶', '东方树叶', '无糖可乐', '零度可乐', '零卡', '0卡', '无糖汽水'
]

const NON_ZERO_DRINK_EXCLUSIONS = [
  '拿铁', '摩卡', '玛奇朵', '卡布奇诺', '奶盖', '奶茶', '芝士', '糖', '蜂蜜', '果茶', '果汁',
  '燕麦奶', '生椰', '椰乳', '炼乳', '奶油', '饼干', '蛋糕', '冰淇淋', '雪糕', '酥', '月饼', '巧克力'
]

const NAME_PUNCTUATION = '，。；：、,.!?！？()（）[]【】-_/·'

function normalizeName(text: string): string {
  return [...text.toLowerCase()]
    .filter((char) => !/\s/.test(char) && !NAME_PUNCTUATION.includes(char))
    .join('')
}

function finiteNonNeg(v: number): number {
  return Number.isFinite(v) && v > 0.0 ? Math.min(v, 1_000_000.0) : 0.0
}

function round0(v: number): number {
  return Math.round(finiteNonNeg(v))
}

function round1(v: number): number {
  return Math.round(finiteNonNeg(v) * 10.0) / 10.0
}

function roundNutrition(n: FoodNutrition): FoodNutrition {
  return new FoodNutrition(
    round0(n.kcal),
    round1(n.protein),
    round1(n.fat),
    round1(n.carbs),
    round1(n.fiber),
    round0(n.sodium)
  )
}

function scale(n: FoodNutrition, factor: number): FoodNutrition {
  const f = Number.isFinite(factor) && factor >= 0.0 ? Math.min(factor, 1000.0) : 0.0
  return new FoodNutrition(
    finiteNonNeg(n.kcal * f),
    finiteNonNeg(n.protein * f),
    finiteNonNeg(n.fat * f),
    finiteNonNeg(n.carbs * f),
    finiteNonNeg(n.fiber * f),
    finiteNonNeg(n.sodium * f)
  )
}

function sanitizeGrams(grams: number | null, defaultGrams: number, min: number): number {
  const raw = grams !== null && Number.isFinite(grams) && grams > 0.0 ? grams : defaultGrams
  const safe = Number.isFinite(raw) && raw > 0.0 ? raw : defaultGrams
  return Math.min(2000.0, Math.max(min, safe))
}

function isPlausible(n: FoodNutrition, allowZero: boolean): boolean {
  const vals = [n.kcal, n.protein, n.fat, n.carbs, n.fiber, n.sodium]
  if (vals.some((value) => !Number.isFinite(value) || value < 0.0)) return false
  if (n.kcal > 4000.0 || n.protein > 300.0 || n.fat > 300.0 || n.carbs > 500.0) return false
  return allowZero || n.kcal > 0.0 || n.protein > 0.0 || n.fat > 0.0 || n.carbs > 0.0
}

function enforceMacroConsistency(n: FoodNutrition): FoodNutrition {
  const p = finiteNonNeg(n.protein)
  const f = finiteNonNeg(n.fat)
  const c = finiteNonNeg(n.carbs)
  const rawKcal = finiteNonNeg(n.kcal)
  const macroKcal = p * 4.0 + f * 9.0 + c * 4.0
  let kcal: number
  if (macroKcal <= 1.0) kcal = rawKcal
  else if (rawKcal <= 1.0) kcal = macroKcal
  else if (Math.abs(rawKcal - macroKcal) / macroKcal > 0.20) kcal = macroKcal
  else kcal = rawKcal
  return new FoodNutrition(kcal, p, f, c, finiteNonNeg(n.fiber), finiteNonNeg(n.sodium))
}

/**
 * 本地食物表与 AI 估算融合：
 * 差距 ≤35% 时做 60% 本地表 + 40% AI（兼顾实际做法细节）；
 * 差距 >35% 时以本地表 85% 为主，防止模型严重高估或低估。
 */
function reconcile(table: FoodNutrition, ai: FoodNutrition): FoodNutrition {
  const base = Math.max(table.kcal, 10.0)
  const relDiff = Math.abs(ai.kcal - table.kcal) / base
  const wTable = relDiff <= 0.35 ? 0.60 : 0.85
  const wAi = 1.0 - wTable
  const blend = (a: number, b: number): number => a * wTable + b * wAi
  const blended = new FoodNutrition(
    blend(table.kcal, ai.kcal),
    blend(table.protein, ai.protein),
    blend(table.fat, ai.fat),
    blend(table.carbs, ai.carbs),
    ai.fiber > 0.0 ? blend(table.fiber, ai.fiber) : table.fiber,
    ai.sodium > 0.0 ? blend(table.sodium, ai.sodium) : table.sodium
  )
  return enforceMacroConsistency(blended)
}

function isAlreadyPreparedDishName(name: string): boolean {
  return PREPARED_NAME_MARKERS.some((marker) => name.includes(marker))
}

function isAlreadyPreparedDish(food: MealFood): boolean {
  if (PREPARED_CATEGORIES.has(food.category)) return true
  // 主食/肉蛋/豆制品里含明显烹调油脂和钠的成品（如炒饭、肉包、香肠、香干、油豆腐）不再二次加油盐
  if (food.per100g.fat >= 4.0 && food.per100g.sodium >= 200.0) return true
  return isAlreadyPreparedDishName(food.name)
}

function applyCooking(base: FoodNutrition, grams: number, foodName: string, cooking: CookingMethod): FoodNutrition {
  if (cooking === CookingMethod.RAW_STEAMED || isAlreadyPreparedDishName(foodName)) return base
  const factor = grams / 100.0
  const addFat = cooking.extraFatPer100g * factor
  const addSodium = cooking.extraSodiumPer100g * factor
  return new FoodNutrition(
    base.kcal + addFat * 9.0,
    base.protein,
    base.fat + addFat,
    base.carbs,
    base.fiber,
    base.sodium + addSodium
  )
}

function isZeroCalDrink(name: string, category: string): boolean {
  const n = name.trim()
  if (n.length === 0) return false
  if (['主食', '蛋白质', '蔬菜', '水果', '零食甜点'].includes(category)) return false
  if (NON_ZERO_DRINK_EXCLUSIONS.some((marker) => n.includes(marker) && !n.includes('无糖'))) return false
  return ZERO_CAL_DRINK_MARKERS.some((marker) => n.includes(marker))
}

function hasFormConflict(queryNorm: string, foodName: string): boolean {
  const foodNorm = normalizeName(foodName)
  return FORM_SUFFIX_MARKERS.some((marker) => queryNorm.includes(marker) && !foodNorm.includes(marker))
}

function isCategoryCompatible(food: MealFood, requestedCategory: string, exact: boolean): boolean {
  const req = requestedCategory.trim()
  if (req.length === 0 || req === '其他') return true
  const fc = food.category.trim()
  // 精确命中只在极明显冲突时拦截（如把「黄油」当蔬菜）
  if (exact) return true
  switch (req) {
    case '零食甜点':
      return ['零食', '坚果', '饮品', '快餐', '早餐'].includes(fc)
    case '水果':
      return fc === '水果'
    case '蔬菜':
      return ['蔬菜', '菜品', '汤羹'].includes(fc)
    case '奶类':
    case '奶饮':
      return ['乳品', '饮品', '豆制品'].includes(fc)
    case '主食':
      return ['主食', '早餐', '快餐', '菜品', '汤羹'].includes(fc)
    case '蛋白质':
      return ['肉蛋水产', '豆制品', '菜品', '快餐', '早餐', '汤羹', '坚果'].includes(fc)
    default:
      return true
  }
}

function stripCookingPrefix(norm: string): string {
  let cur = norm
  for (const prefix of COOKING_PREFIXES) {
    if (cur.startsWith(prefix) && cur.length > prefix.length) {
      cur = cur.slice(prefix.length)
    }
  }
  return cur
}

function defaultGramsForCategory(category: string): number {
  switch (category) {
    case '主食':
      return 150.0
    case '蛋白质':
      return 110.0
    case '蔬菜':
      return 150.0
    case '水果':
      return 150.0
    case '奶类':
    case '奶饮':
      return 220.0
    case '零食甜点':
      return 50.0
    default:
      return 100.0
  }
}

function fallbackPer100g(category: string): FoodNutrition {
  switch (category) {
    case '主食':
      return new FoodNutrition(135.0, 3.5, 1.0, 28.0, 1.2, 40.0)
    case '蛋白质':
      return new FoodNutrition(165.0, 19.0, 9.0, 2.0, 0.2, 180.0)
    case '蔬菜':
      return new FoodNutrition(30.0, 2.0, 0.4, 5.0, 2.2, 35.0)
    case '水果':
      return new FoodNutrition(52.0, 0.6, 0.2, 13.0, 2.0, 2.0)
    case '奶类':
    case '奶饮':
      return new FoodNutrition(64.0, 3.2, 3.4, 5.0, 0.0, 45.0)
    case '零食甜点':
      return new FoodNutrition(360.0, 5.0, 16.0, 48.0, 1.8, 220.0)
    default:
      return new FoodNutrition(110.0, 4.0, 4.0, 14.0, 1.0, 120.0)
  }
}

/**
 * 严格本地食物匹配：避免单字误配（凤梨酥→梨、虾条→虾）、形态词误配（黄豆芽→黄豆、玉米油→玉米）
 * 及跨品类误配（酸奶蛋糕→酸奶）。支持剥离常见烹饪前缀后精确匹配原料（白灼虾→虾、清蒸西兰花→西兰花）。
 */
function matchLocalFood(name: string, category: string): MealFood | null {
  const rawNorm = normalizeName(name)
  if (rawNorm.length === 0) return null

  // 先尝试原名与剥离烹饪前缀后的核心名精确命中
  const stripped = stripCookingPrefix(rawNorm)
  const directCandidates = MealLog.matchFoods(name, 12)
  const directExact = directCandidates.find(
    (match) => match.score === 100 && isCategoryCompatible(match.food, category, true)
  )
  if (directExact !== undefined) return directExact.food

  if (stripped.length > 0 && stripped !== rawNorm) {
    const strippedMatches = MealLog.matchFoods(stripped, 8)
    const strippedExact = strippedMatches.find(
      (match) => match.score === 100 && isCategoryCompatible(match.food, category, true)
    )
    if (strippedExact !== undefined) return strippedExact.food
  }

  // 模糊命中必须通过：非单字、形态词不冲突、分类兼容、覆盖率 ≥ 0.5
  const queryToCompare = stripped.length > 0 ? stripped : rawNorm
  let pool = directCandidates
  if (stripped.length > 0 && stripped !== rawNorm) {
    const seen = new Set<string>()
    pool = []
    for (const match of [...directCandidates, ...MealLog.matchFoods(stripped, 8)]) {
      if (!seen.has(match.food.id)) {
        seen.add(match.food.id)
        pool.push(match)
      }
    }
  }

  const fuzzy = pool.find((match) => {
    const cand = match.matchedText
    if (cand.length <= 1) return false
    if (!isCategoryCompatible(match.food, category, false)) return false
    if (hasFormConflict(rawNorm, match.food.name)) return false
    const maxLen = Math.max(queryToCompare.length, cand.length, 1)
    const minLen = Math.min(queryToCompare.length, cand.length)
    const coverage = minLen / maxLen
    // 仅当包含关系成立且长度覆盖率足够时才接受
    return (queryToCompare.includes(cand) || cand.includes(queryToCompare)) && coverage >= 0.5
  })
  return fuzzy === undefined ? null : fuzzy.food
}

function scaleNutrition(old: FoodNutrition, oldGrams: number, newGrams: number): FoodNutrition {
  if (!Number.isFinite(oldGrams) || !Number.isFinite(newGrams) || oldGrams <= 0.0 || newGrams <= 0.0) return old
  // 1g 相对常见一份（约 150–300g）会小于 1/20，下限放宽到 1/2000，上限仍防异常放大。
  const ratio = Math.min(20.0, Math.max(0.0005, newGrams / oldGrams))
  return roundNutrition(scale(old, ratio))
}

/** 整餐或整天的营养汇总。 */
export interface MealNutritionSummary {
  total: FoodNutrition
  kcalMin: number
  kcalMax: number
  exactCount: number
  calibratedCount: number
  itemCount: number
}

/** Kotlin `MealNutritionSummary.EMPTY` companion 的对照。 */
export const MealNutritionSummary = {
  EMPTY: {
    total: FoodNutrition.ZERO,
    kcalMin: 0.0,
    kcalMax: 0.0,
    exactCount: 0,
    calibratedCount: 0,
    itemCount: 0
  } as MealNutritionSummary
}

/** Kotlin `MealNutritionSummary.hasNutrition` getter 的对照。 */
export function hasNutrition(summary: MealNutritionSummary): boolean {
  return (
    summary.itemCount > 0 &&
    (summary.total.kcal > 0.0 ||
      summary.total.sodium > 0.0 ||
      summary.exactCount > 0 ||
      summary.calibratedCount > 0)
  )
}

/** 四层高精度餐食营养估算器（纯函数，可单测）。 */
export const MealNutritionEstimator = {
  /**
   * 估算单条食物的营养与诚实区间。
   *
   * @param name 食物名称
   * @param category 粗分类（主食/蛋白质/蔬菜/水果/奶类/零食甜点/其他）
   * @param grams 用户或 AI 估算克数（≤0 时按本地默认份量或分类默认份量）
   * @param tags 属性标签（如 fried / pickled_salted）
   * @param cookingKey 模型识别出的烹饪方式 key，可空
   * @param aiTotal 若模型直接返回了该份的估算营养（非每 100g），传此项参与交叉校验
   * @param exactPer100g 若来自包装营养成分表扫描，传精确每 100g 数据
   */
  estimateItem(
    name: string,
    category: string,
    grams: number | null = null,
    tags: ReadonlySet<string> = new Set<string>(),
    cookingKey: string | null = null,
    aiTotal: FoodNutrition | null = null,
    exactPer100g: FoodNutrition | null = null
  ): NutritionEstimate {
    // 1) 包装精确数据优先
    if (exactPer100g !== null) {
      const g = sanitizeGrams(grams, 100.0, 1.0)
      const factor = g / 100.0
      const n = roundNutrition(scale(exactPer100g, factor))
      return {
        grams: round1(g),
        nutrition: n,
        kcalMin: round0(n.kcal * 0.95),
        kcalMax: round0(n.kcal * 1.05),
        source: NutritionSource.PACKAGED_EXACT,
        note: `按包装营养表 ${round0(g)}g 计算`
      }
    }

    // 1.5) 零卡/极低卡纯饮品保护（黑咖啡、无糖茶、苏打水等绝不落入高热量兜底）
    if (isZeroCalDrink(name, category)) {
      const g = sanitizeGrams(grams, 300.0, 1.0)
      const validZeroAi =
        aiTotal !== null && isPlausible(aiTotal, true) && aiTotal.kcal <= 15.0 ? aiTotal : null
      const n = roundNutrition(validZeroAi ?? new FoodNutrition(0.0, 0.0, 0.0, 0.0, 0.0, 5.0))
      return {
        grams: round1(g),
        nutrition: n,
        kcalMin: 0.0,
        kcalMax: round0(Math.min(n.kcal + 5.0, 15.0)),
        source: NutritionSource.LOCAL_TABLE_CALIBRATED,
        note: `无糖/低卡饮品，估算约 ${round0(g)}ml`
      }
    }

    const matched = matchLocalFood(name, category)
    const cooking = CookingMethod.fromKey(cookingKey) ?? CookingMethod.infer(name, tags)

    // 2) 本地食物表精准命中 → 以本地每 100g 为基准 + 非成品才加烹饪修正，再与 AI 估算交叉校准
    if (matched !== null) {
      const g = sanitizeGrams(grams, matched.baseGrams, 1.0)
      const prepared = isAlreadyPreparedDish(matched)
      const tableBase = prepared
        ? scale(matched.per100g, g / 100.0)
        : applyCooking(scale(matched.per100g, g / 100.0), g, matched.name, cooking)
      const validAi = aiTotal !== null && isPlausible(aiTotal, matched.per100g.kcal <= 5.0) ? aiTotal : null
      const finalNutrition =
        validAi !== null ? reconcile(tableBase, enforceMacroConsistency(validAi)) : tableBase
      const spread = grams !== null && Number.isFinite(grams) && grams > 0.0 ? 0.12 : 0.18
      const rounded = roundNutrition(finalNutrition)
      let note = `参考「${matched.name}」估算，约 ${round0(g)}g`
      if (cooking !== CookingMethod.RAW_STEAMED && !prepared) {
        note += '，已算上烹调油盐'
      }
      return {
        grams: round1(g),
        nutrition: rounded,
        kcalMin: round0(rounded.kcal * (1.0 - spread)),
        kcalMax: round0(rounded.kcal * (1.0 + spread)),
        source:
          (grams !== null && Number.isFinite(grams) && grams > 0.0) || validAi !== null
            ? NutritionSource.LOCAL_TABLE_CALIBRATED
            : NutritionSource.LOCAL_DEFAULT,
        note
      }
    }

    // 3) 库外食物但模型给了宏量 → 做 4/9/4 热量自洽校正
    const validAi = aiTotal !== null && isPlausible(aiTotal, false) ? aiTotal : null
    if (validAi !== null) {
      const g = sanitizeGrams(grams, defaultGramsForCategory(category), 1.0)
      const consistent = roundNutrition(enforceMacroConsistency(validAi))
      return {
        grams: round1(g),
        nutrition: consistent,
        kcalMin: round0(consistent.kcal * 0.82),
        kcalMax: round0(consistent.kcal * 1.18),
        source: NutritionSource.AI_ESTIMATED,
        note: `AI 估算，约 ${round0(g)}g`
      }
    }

    // 4) 分类保守兜底（无库匹配、无 AI 估算时，保证手动添加也有合理参考）
    const g = sanitizeGrams(grams, defaultGramsForCategory(category), 1.0)
    const per100 = fallbackPer100g(category)
    const n = roundNutrition(applyCooking(scale(per100, g / 100.0), g, name, cooking))
    return {
      grams: round1(g),
      nutrition: n,
      kcalMin: round0(n.kcal * 0.78),
      kcalMax: round0(n.kcal * 1.22),
      source: NutritionSource.LOCAL_DEFAULT,
      note: `按常见分量估算，约 ${round0(g)}g`
    }
  },

  matchLocalFood,
  scaleNutrition,
  enforceMacroConsistency,

  /** 合并一餐或一天的多项估算。 */
  summarize(estimates: NutritionEstimate[]): MealNutritionSummary {
    if (estimates.length === 0) return MealNutritionSummary.EMPTY
    const total = new FoodNutrition(
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.kcal), 0.0),
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.protein), 0.0),
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.fat), 0.0),
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.carbs), 0.0),
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.fiber), 0.0),
      estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.nutrition.sodium), 0.0)
    )
    return {
      total: roundNutrition(total),
      kcalMin: round0(estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.kcalMin), 0.0)),
      kcalMax: round0(estimates.reduce((sum, estimate) => sum + finiteNonNeg(estimate.kcalMax), 0.0)),
      exactCount: estimates.filter((estimate) => estimate.source === NutritionSource.PACKAGED_EXACT).length,
      calibratedCount: estimates.filter(
        (estimate) => estimate.source === NutritionSource.LOCAL_TABLE_CALIBRATED
      ).length,
      itemCount: estimates.length
    }
  }
}
