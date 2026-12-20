import type { DBSchema } from 'idb'
import type {
  AiUsageEntity,
  BodyMetricEntity,
  ConsultSessionEntity,
  CustomFoodEntity,
  CustomGlycemicEntity,
  CustomStandardEntity,
  HistoryEntity,
  MealEntity,
  MemoryEntity,
  WaterEntity
} from './Entities'
import type { StoredReview } from './MealReviewStore'

/** IndexedDB 数据库名，与设计约定一致。 */
export const DATABASE_NAME = 'nutrilens'
/** 持久化结构版本；只在快照结构变化时递增（对应 AppDatabase 的升级/回填）。 */
export const SNAPSHOT_VERSION = 1
export const SNAPSHOT_KEY = 'main'

export const TABLE_NAMES = [
  'history',
  'meal',
  'memory',
  'consult_session',
  'water_log',
  'ai_usage',
  'custom_food',
  'custom_standard',
  'custom_gi',
  'body_metric'
] as const

export type TableName = (typeof TABLE_NAMES)[number]

/** 使用自增 id 的表；custom_food/custom_standard/custom_gi 使用字符串主键。 */
export const AUTO_TABLE_NAMES = [
  'history',
  'meal',
  'memory',
  'consult_session',
  'water_log',
  'ai_usage',
  'body_metric'
] as const

export type AutoTable = (typeof AUTO_TABLE_NAMES)[number]

export interface AutoSequences {
  history: number
  meal: number
  memory: number
  consult_session: number
  water_log: number
  ai_usage: number
  body_metric: number
}

export interface SnapshotTables {
  history: HistoryEntity[]
  meal: MealEntity[]
  memory: MemoryEntity[]
  consult_session: ConsultSessionEntity[]
  water_log: WaterEntity[]
  ai_usage: AiUsageEntity[]
  custom_food: CustomFoodEntity[]
  custom_standard: CustomStandardEntity[]
  custom_gi: CustomGlycemicEntity[]
  body_metric: BodyMetricEntity[]
}

/** `snapshots` store 中 key `main` 的完整值。 */
export interface DataSnapshot {
  version: number
  savedAt: number
  tables: SnapshotTables
  /** 每张自增表「下一个可用 id」。删除行不会回退，与 SQLite AUTOINCREMENT 一致。 */
  sequences: AutoSequences
  /** 餐食点评缓存（按餐 `meal_<id>` 与按天 `day_<dateKey>` 两种键）。 */
  reviews: Record<string, StoredReview>
}

export interface NutriLensDB extends DBSchema {
  snapshots: { key: string; value: DataSnapshot }
  /** key 为图片路径标识（如 `scans/scan_1720000000000.jpg`），value 为原图 Blob。 */
  images: { key: string; value: Blob }
}

export function emptySnapshotTables(): SnapshotTables {
  return {
    history: [],
    meal: [],
    memory: [],
    consult_session: [],
    water_log: [],
    ai_usage: [],
    custom_food: [],
    custom_standard: [],
    custom_gi: [],
    body_metric: []
  }
}

export function emptySequences(): AutoSequences {
  return {
    history: 1,
    meal: 1,
    memory: 1,
    consult_session: 1,
    water_log: 1,
    ai_usage: 1,
    body_metric: 1
  }
}
