/**
 * 与 Android Room 实体一一对应的记录类型。
 *
 * 字段名、可空性、默认值沿用 `com.nutrilens.app.data` 的 Kotlin data class；Long 时间戳统一为
 * number（毫秒），自增 id 为 number。`New*` 类型是插入时的入参：Kotlin 构造函数的默认参数在
 * TS 里表现为可省略字段（id 缺省/为 0 时由 DAO 分配自增 id）。
 */

type WithOptional<T, K extends keyof T> = Omit<T, K> & Partial<Pick<T, K>>

export const HISTORY_KIND = {
  NUTRITION: 'nutrition',
  INGREDIENTS: 'ingredients',
  PRODUCT: 'product'
} as const

/** 一条历史扫描记录。rawText 保留原始识别文本，打开详情时可重新解析。 */
export interface HistoryEntity {
  id: number
  createdAt: number
  title: string
  rawText: string
  verdictLevel: string
  verdictTitle: string
  verdictSummary: string
  energyKJ: number
  sodiumMg: number
  sugarG: number
  /** 识别所用原图的路径标识；手动输入或旧版本记录为 null。 */
  imagePath: string | null
  /** nutrition（营养成分表）/ ingredients（配料表）/ product（商品库）。 */
  kind: string
  /** 列表摘要行（配料表记录用，如「配料 6 项 · 添加剂 0 种」）。 */
  subtitle: string
  /** 预置示例记录；有真实记录后列表不再展示。 */
  isSample: boolean
  /** photo 看图 / text 文字 / manual 手填 / barcode 商品库；旧记录为空。 */
  source: string
}

export type NewHistoryEntity = WithOptional<
  HistoryEntity,
  'id' | 'imagePath' | 'kind' | 'subtitle' | 'isSample' | 'source'
>

export function isIngredientsHistory(item: Pick<HistoryEntity, 'kind'>): boolean {
  return item.kind === HISTORY_KIND.INGREDIENTS
}

/** 一条餐食记录与用户确认后的营养汇总。 */
export interface MealEntity {
  id: number
  eatenAt: number
  mealType: string
  imagePath: string | null
  /** 已确认食物的 JSON（含识别值）。 */
  itemsJson: string
  kcalMid: number | null
  proteinG: number | null
  fatG: number | null
  carbG: number | null
  fiberG: number | null
  sodiumMg: number | null
  source: string
  createdAt: number
  /** 最后更新时间；旧记录与 createdAt 对齐。 */
  updatedAt: number
}

export type NewMealEntity = WithOptional<
  MealEntity,
  | 'id'
  | 'imagePath'
  | 'kcalMid'
  | 'proteinG'
  | 'fatG'
  | 'carbG'
  | 'fiberG'
  | 'sodiumMg'
  | 'updatedAt'
>

/** 一条用户记忆，category 取值见 engine 的 MemoryCategory。 */
export interface MemoryEntity {
  id: number
  category: string
  content: string
  /** 来源："chat" / "scan" / "user" */
  source: string
  firstSeenAt: number
  lastSeenAt: number
  mentions: number
  status: string
}

export type NewMemoryEntity = WithOptional<MemoryEntity, 'id' | 'mentions' | 'status'>

export const MEMORY_STATUS = {
  ACTIVE: 'active',
  ARCHIVED: 'archived'
} as const

/** 咨询会话：消息整体存为 JSON，侧边栏只需要 id/标题/更新时间。 */
export interface ConsultSessionEntity {
  id: number
  title: string
  messagesJson: string
  createdAt: number
  updatedAt: number
  pinned: boolean
}

export type NewConsultSessionEntity = WithOptional<ConsultSessionEntity, 'id' | 'pinned'>

/** 一次饮水记录。 */
export interface WaterEntity {
  id: number
  at: number
  ml: number
}

export type NewWaterEntity = WithOptional<WaterEntity, 'id'>

/** 一次 AI 操作的 token / 费用记录。 */
export interface AiUsageEntity {
  id: number
  createdAt: number
  purpose: string
  provider: string
  model: string
  requests: number
  promptTokens: number
  cacheHitTokens: number
  cacheMissTokens: number
  completionTokens: number
  reasoningTokens: number
  searchCalls: number
  fetchCalls: number
  /** 估算费用（元）；没有内置价格的服务商为 null。 */
  costYuan: number | null
  elapsedMs: number
  ok: boolean
  note: string
}

export type NewAiUsageEntity = WithOptional<AiUsageEntity, 'id'>

/** Kotlin `AiUsageEntity.totalTokens` 的只读计算属性。 */
export function aiUsageTotalTokens(e: Pick<AiUsageEntity, 'promptTokens' | 'completionTokens'>): number {
  return e.promptTokens + e.completionTokens
}

/** AI 查证补充的本库食物（normalizedName 唯一）。 */
export interface CustomFoodEntity {
  id: string
  normalizedName: string
  name: string
  aliasesJson: string
  category: string
  baseGrams: number
  kcal: number
  proteinG: number
  fatG: number
  carbsG: number
  fiberG: number
  sodiumMg: number
  source: string
  confidence: number
  createdAt: number
}

export type NewCustomFoodEntity = WithOptional<CustomFoodEntity, 'source' | 'confidence'>

/** AI 联网核对后补充的食品标准（code 为主键）。 */
export interface CustomStandardEntity {
  code: string
  year: string
  title: string
  category: string
  kind: string
  scope: string
  keyPointsJson: string
  grades: string
  howToPick: string
  relatedJson: string
  sourcesJson: string
  createdAt: number
}

export type NewCustomStandardEntity = WithOptional<
  CustomStandardEntity,
  'year' | 'kind' | 'grades' | 'howToPick' | 'relatedJson' | 'sourcesJson'
>

/** AI 联网核对后补充的 GI 食物（id 为归一化名称）。 */
export interface CustomGlycemicEntity {
  id: string
  name: string
  category: string
  gi: number
  note: string
  source: string
  createdAt: number
}

export type NewCustomGlycemicEntity = WithOptional<CustomGlycemicEntity, 'note' | 'source'>

export const AI_GLYCEMIC_SOURCE = 'AI 联网补充'

/** 与 `CustomGlycemicEntity.normalizeName` 一致：去首尾空白、转小写、去掉半角/全角空格。 */
export function normalizeGlycemicName(name: string): string {
  return name.trim().toLowerCase().replace(/ /g, '').replace(/\u3000/g, '')
}

/** 体重/腰围/血压/血糖/尿酸记录；kind 取 engine BodyMetricKind 的 key。 */
export interface BodyMetricEntity {
  id: number
  kind: string
  value: number
  /** 血压的舒张压；其它类型为 null。 */
  second: number | null
  at: number
  note: string
}

export type NewBodyMetricEntity = WithOptional<BodyMetricEntity, 'id' | 'second' | 'note'>
