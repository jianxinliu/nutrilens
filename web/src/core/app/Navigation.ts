/**
 * [INPUT]: 依赖 ../engine/MealLog 的 FoodNutrition、../engine/MealNutritionEstimator 的 NutritionSource、../logic/TrustOrigin 的 TrustOrigin
 * [OUTPUT]: 导出 Screen、TAB_ROOTS、ScreenBackStack、ScanMode、AiTopic、MealFoodEntry、MealJournalMeta、MealDraft、RecognitionSource、MemoryAlert、PendingMemory、UiState 及工厂
 * [POS]: 应用导航、返回栈与界面状态的纯数据模型（对应 Android vm/MainViewModel.kt 的导航类型、MealItemsCodec.kt 的 MealJournalMeta 与 ScreenBackStack）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { FoodNutrition } from '../engine/MealLog'
import type { NutritionSource } from '../engine/MealNutritionEstimator'
import type { TrustOrigin } from '../logic/TrustOrigin'

export enum Screen {
  // 底部导航主页面
  HOME = 'HOME',
  HISTORY = 'HISTORY',
  MEAL = 'MEAL',
  CONSULT = 'CONSULT',
  SETTINGS = 'SETTINGS',
  // 二级 / 全屏页面
  SCAN = 'SCAN',
  MEAL_SCAN = 'MEAL_SCAN',
  MEAL_CONFIRM = 'MEAL_CONFIRM',
  RESULT = 'RESULT',
  MANUAL = 'MANUAL',
  ABOUT = 'ABOUT',
  AI = 'AI',
  INGREDIENT_RESULT = 'INGREDIENT_RESULT',
  ADDITIVES = 'ADDITIVES',
  USAGE = 'USAGE',
  MEMORY = 'MEMORY',
  AI_SETTINGS = 'AI_SETTINGS',
  APPEARANCE = 'APPEARANCE',
  PRODUCT_RESULT = 'PRODUCT_RESULT',
  FOOD_STANDARDS = 'FOOD_STANDARDS',
  GLYCEMIC = 'GLYCEMIC',
  MEAL_WEEK = 'MEAL_WEEK',
  DIET_SCHOOL = 'DIET_SCHOOL',
  BODY_METRIC = 'BODY_METRIC',
  SEASONAL_VEGETABLES = 'SEASONAL_VEGETABLES',
  FOOD_HERB_SAFETY = 'FOOD_HERB_SAFETY'
}

/** 底部导航的根页面。 */
export const TAB_ROOTS: ReadonlySet<Screen> = new Set<Screen>([
  Screen.HOME,
  Screen.HISTORY,
  Screen.MEAL,
  Screen.CONSULT,
  Screen.SETTINGS
])

/**
 * 页面返回栈：只记录「从哪来」，不持有页面状态，方便单独测试。
 * 底部 tab 根页面不进栈；切到根页面时清空，tab 之间不叠加历史。
 */
export class ScreenBackStack {
  private readonly entries: Screen[] = []
  private readonly roots: ReadonlySet<Screen>

  constructor(roots: ReadonlySet<Screen> = TAB_ROOTS) {
    this.roots = roots
  }

  /** 记录一次 from→target 切换；replace 表示替换当前页，不留返回记录。 */
  record(from: Screen, target: Screen, replace = false): void {
    if (from === target) return
    if (replace || this.roots.has(target)) {
      this.entries.length = 0
      return
    }
    // 目标页正是栈顶页（A→B→A 的一步回退）：弹栈即可，不必再压一条重复项
    if (this.entries.length > 0 && this.entries[this.entries.length - 1] === target) {
      this.entries.pop()
      return
    }
    this.entries.push(from)
  }

  pop(): Screen | null {
    return this.entries.pop() ?? null
  }

  get size(): number {
    return this.entries.length
  }
}

export enum ScanMode {
  NUTRITION = 'NUTRITION',
  INGREDIENTS = 'INGREDIENTS',
  BARCODE = 'BARCODE'
}

export enum AiTopic {
  NUTRITION = 'NUTRITION',
  INGREDIENTS = 'INGREDIENTS',
  GENERAL = 'GENERAL'
}

/** 餐食情境与餐后体感标签（全部可选，一键点选，0 强制门槛；与 Android MealJournalMeta 同构）。 */
export interface MealJournalMeta {
  /** 用餐场景：自制 / 外卖 / 堂食 / 聚餐 / 零食加餐。 */
  context: string
  /** 饱腹感：刚好 / 略饿 / 偏饱 / 撑了。 */
  satiety: string
  /** 餐后体感（多选）：精力好 / 犯困 / 胀气 / 胃不适 / 口渴 / 很满足。 */
  feelings: ReadonlySet<string>
  /** 可选一句手账备注。 */
  note: string
}

export function mealJournalMeta(init: Partial<MealJournalMeta> = {}): MealJournalMeta {
  return {
    context: init.context ?? '',
    satiety: init.satiety ?? '',
    feelings: init.feelings ?? new Set<string>(),
    note: init.note ?? ''
  }
}

export function journalIsEmpty(journal: MealJournalMeta): boolean {
  return (
    journal.context.trim() === '' &&
    journal.satiety.trim() === '' &&
    journal.feelings.size === 0 &&
    journal.note.trim() === ''
  )
}

export function journalShortSummary(journal: MealJournalMeta): string {
  const parts: string[] = []
  if (journal.context.trim() !== '') parts.push(journal.context)
  if (journal.satiety.trim() !== '') parts.push(journal.satiety)
  for (const feeling of journal.feelings) parts.push(feeling)
  return parts.join(' · ')
}

export const MEAL_JOURNAL_CONTEXTS = ['自制', '外卖', '堂食', '聚餐', '加餐'] as const
export const MEAL_JOURNAL_SATIETY_OPTIONS = ['刚好', '略饿', '偏饱', '撑了'] as const
export const MEAL_JOURNAL_FEELING_OPTIONS = ['精力好', '很满足', '犯困', '胀气', '口渴', '胃不适'] as const

/** 一餐里的一条食物：名称、分类、属性标签与校准后的份量/营养估算。 */
export interface MealFoodEntry {
  name: string
  category: string
  /** 属性标签（MealFoodTags 的 key），供膳食结构评估使用；识别不到时为空。 */
  tags: ReadonlySet<string>
  /** 清水类饮品可见容量时保留，供保存时写入饮水；固态食物一般为 null。 */
  volumeMl: number | null
  /** 估算或用户微调后的可食部克数。 */
  grams: number | null
  /** 烹饪方式 key（steamed/stir_fry/braised/fried）。 */
  cooking: string | null
  /** 校准后的该份营养估算。 */
  nutrition: FoodNutrition | null
  /** 热量合理区间下限（kcal）。 */
  kcalMin: number | null
  /** 热量合理区间上限（kcal）。 */
  kcalMax: number | null
  /** 营养估算来源（包装精确 / 本地食物表校准 / AI 估算 / 分类默认）。 */
  nutritionSource: NutritionSource | null
  /** 校准依据简短说明。 */
  nutritionNote: string
  /** 从已识别包装带入的配料原文。没有则为空。 */
  ingredients: string
}

export function mealFoodEntry(init: Partial<MealFoodEntry> & Pick<MealFoodEntry, 'name' | 'category'>): MealFoodEntry {
  return {
    name: init.name,
    category: init.category,
    tags: init.tags ?? new Set<string>(),
    volumeMl: init.volumeMl ?? null,
    grams: init.grams ?? null,
    cooking: init.cooking ?? null,
    nutrition: init.nutrition ?? null,
    kcalMin: init.kcalMin ?? null,
    kcalMax: init.kcalMax ?? null,
    nutritionSource: init.nutritionSource ?? null,
    nutritionNote: init.nutritionNote ?? '',
    ingredients: init.ingredients ?? ''
  }
}

export interface MealDraft {
  imagePath: string | null
  foods: MealFoodEntry[]
  mealType: string
  /** 模型对这一餐的整体评价，保存后写入 itemsJson。 */
  review: string
  mealTime: number
  /** 非空表示正在编辑一条已保存的记录（保存时更新而不是新增）。 */
  editingMealId: number | null
  /** 这一餐是怎么来的；null 表示判断不出来，界面不给来源标注。 */
  origin: TrustOrigin | null
  /** 可选的用餐情境、饱腹感与餐后体感标签。 */
  journal: MealJournalMeta
}

export function mealDraft(init: Partial<MealDraft> & Pick<MealDraft, 'foods' | 'mealType'>): MealDraft {
  return {
    imagePath: init.imagePath ?? null,
    foods: init.foods,
    mealType: init.mealType,
    review: init.review ?? '',
    mealTime: init.mealTime ?? Date.now(),
    editingMealId: init.editingMealId ?? null,
    origin: init.origin ?? null,
    journal: init.journal ?? mealJournalMeta()
  }
}

/** 识别来源：origin=这份结果是怎么来的；note=疑似错印、回退原因等备注。 */
export interface RecognitionSource {
  note: string
  origin: TrustOrigin
}

/** 结果页上按记忆给出的提醒（由本地规则产生，不经过模型）。 */
export interface MemoryAlert {
  level: string
  title: string
  detail: string
}

/** 模型想记住的一条信息，等用户确认；5 秒无操作自动保存。 */
export interface PendingMemory {
  id: string
  category: string
  content: string
  remainingSec: number
}

export interface UiState {
  screen: Screen
  processing: boolean
  statusText: string
  error: string | null
  debugText: string | null
  aiTesting: boolean
  aiTestMessage: string | null
  scanMode: ScanMode
}

export function initialUiState(): UiState {
  return {
    screen: Screen.HOME,
    processing: false,
    statusText: '',
    error: null,
    debugText: null,
    aiTesting: false,
    aiTestMessage: null,
    scanMode: ScanMode.NUTRITION
  }
}
