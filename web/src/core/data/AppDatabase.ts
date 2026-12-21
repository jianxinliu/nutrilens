import { openDB, deleteDB, type IDBPDatabase } from 'idb'
import {
  DATABASE_NAME,
  SNAPSHOT_KEY,
  SNAPSHOT_VERSION,
  TABLE_NAMES,
  AUTO_TABLE_NAMES,
  emptySequences,
  emptySnapshotTables,
  type AutoSequences,
  type AutoTable,
  type DataSnapshot,
  type NutriLensDB,
  type SnapshotTables
} from './DatabaseSchema'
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
  NewAiUsageEntity,
  NewBodyMetricEntity,
  NewConsultSessionEntity,
  NewCustomFoodEntity,
  NewCustomGlycemicEntity,
  NewCustomStandardEntity,
  NewHistoryEntity,
  NewMealEntity,
  NewMemoryEntity,
  NewWaterEntity,
  WaterEntity
} from './Entities'
import { MEMORY_STATUS } from './Entities'
import { MealReviewStore } from './MealReviewStore'
import { ScanImageStore, type ScanImageStoreOptions } from './ScanImageStore'
import { backfillSnapshotTables } from './MealMigrations'

/** DAO 用的内部读写上下文：只暴露快照，不暴露 IndexedDB。 */
export interface DataContext {
  readonly snapshot: DataSnapshot
  markDirty(): void
}

function clone<T>(value: T): T {
  return { ...value }
}

function byDesc(a: number, b: number): number {
  return b - a
}

function takeNextId(ctx: DataContext, table: AutoTable): number {
  const id = ctx.snapshot.sequences[table]
  ctx.snapshot.sequences[table] = id + 1
  return id
}

function useExplicitId(ctx: DataContext, table: AutoTable, id: number | undefined): number | null {
  if (id === undefined || !Number.isFinite(id) || id <= 0) return null
  if (ctx.snapshot.sequences[table] <= id) ctx.snapshot.sequences[table] = id + 1
  return id
}

function assertUniqueId(ctx: DataContext, table: TableNameForError, id: number): void {
  if (ctx.snapshot.tables[table].some((e) => e.id === id)) {
    throw new Error(`${table}: id ${id} 已存在（UNIQUE constraint failed）`)
  }
}

type TableNameForError = AutoTable

function emptySnapshot(now: number): DataSnapshot {
  return {
    version: SNAPSHOT_VERSION,
    savedAt: now,
    tables: emptySnapshotTables(),
    sequences: emptySequences(),
    reviews: {}
  }
}

function normalizeSequences(raw: Partial<AutoSequences> | undefined, tables: SnapshotTables): AutoSequences {
  const out = emptySequences()
  for (const name of AUTO_TABLE_NAMES) {
    const provided = raw?.[name]
    let next = typeof provided === 'number' && Number.isFinite(provided) && provided > 0 ? Math.floor(provided) : 1
    for (const row of tables[name] as Array<{ id: number }>) {
      if (typeof row?.id === 'number' && row.id >= next) next = row.id + 1
    }
    out[name] = next
  }
  return out
}

/** 把可能来自旧版本/损坏存储的未知值规整为可用快照。 */
function normalizeSnapshot(raw: unknown, now: number): DataSnapshot {
  if (raw === undefined || raw === null) return emptySnapshot(now)
  if (typeof raw !== 'object') throw new Error('本地快照格式无效：不是对象')
  const v = raw as Partial<DataSnapshot>
  if (typeof v.version === 'number' && v.version !== SNAPSHOT_VERSION) {
    throw new Error(`不支持的本地数据版本：${v.version}（当前 ${SNAPSHOT_VERSION}）`)
  }
  const tables = emptySnapshotTables()
  for (const name of TABLE_NAMES) {
    const list = (v.tables as Partial<SnapshotTables> | undefined)?.[name]
    if (Array.isArray(list)) {
      ;(tables as unknown as Record<string, unknown>)[name] = list.map((row) => ({ ...(row as object) }))
    }
  }
  // 等价于 Android Room 的 onUpgrade：旧快照缺的列补默认值（13→14 meal.updatedAt 等）。
  backfillSnapshotTables(tables as unknown as Record<string, Array<Record<string, unknown>>>)
  const base = emptySnapshot(now)
  return {
    version: SNAPSHOT_VERSION,
    savedAt: typeof v.savedAt === 'number' ? v.savedAt : now,
    tables,
    sequences: normalizeSequences(v.sequences, tables),
    reviews: v.reviews && typeof v.reviews === 'object' ? v.reviews : {}
  }
}

// ---------------------------------------------------------------------------
// DAOs
// ---------------------------------------------------------------------------

export class HistoryDao {
  constructor(private readonly ctx: DataContext) {}

  /** 按 createdAt 降序；与 Kotlin `observeAll()` 的展示顺序一致（lead 约定 all() 同序）。 */
  observeAll(): HistoryEntity[] {
    return this.ctx.snapshot.tables.history
      .map(clone)
      .sort((a, b) => byDesc(a.createdAt, b.createdAt) || byDesc(a.id, b.id))
  }

  all(): HistoryEntity[] {
    return this.observeAll()
  }

  insert(entity: NewHistoryEntity): number {
    const id = useExplicitId(this.ctx, 'history', entity.id) ?? takeNextId(this.ctx, 'history')
    assertUniqueId(this.ctx, 'history', id)
    const row: HistoryEntity = {
      id,
      createdAt: entity.createdAt,
      title: entity.title,
      rawText: entity.rawText,
      verdictLevel: entity.verdictLevel,
      verdictTitle: entity.verdictTitle,
      verdictSummary: entity.verdictSummary,
      energyKJ: entity.energyKJ,
      sodiumMg: entity.sodiumMg,
      sugarG: entity.sugarG,
      imagePath: entity.imagePath ?? null,
      kind: entity.kind ?? 'nutrition',
      subtitle: entity.subtitle ?? '',
      isSample: entity.isSample ?? false,
      source: entity.source ?? ''
    }
    this.ctx.snapshot.tables.history.push(row)
    this.ctx.markDirty()
    return id
  }

  updateRawText(id: number, rawText: string): void {
    const row = this.ctx.snapshot.tables.history.find((e) => e.id === id)
    if (!row) return
    row.rawText = rawText
    this.ctx.markDirty()
  }

  allImagePaths(): string[] {
    return this.ctx.snapshot.tables.history
      .map((e) => e.imagePath)
      .filter((p): p is string => typeof p === 'string' && p.length > 0)
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.history
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.history.length === 0) return
    this.ctx.snapshot.tables.history = []
    this.ctx.markDirty()
  }

  markSample(title: string, rawText: string): void {
    let changed = false
    for (const row of this.ctx.snapshot.tables.history) {
      if (!row.isSample && row.title === title && row.rawText === rawText) {
        row.isSample = true
        changed = true
      }
    }
    if (changed) this.ctx.markDirty()
  }
}

export class MealDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): MealEntity[] {
    return this.ctx.snapshot.tables.meal
      .map(clone)
      .sort((a, b) => byDesc(a.eatenAt, b.eatenAt) || byDesc(a.id, b.id))
  }

  all(): MealEntity[] {
    return this.observeAll()
  }

  observeBetween(startInclusive: number, endExclusive: number): MealEntity[] {
    return this.observeAll().filter((e) => e.eatenAt >= startInclusive && e.eatenAt < endExclusive)
  }

  findById(id: number): MealEntity | null {
    const row = this.ctx.snapshot.tables.meal.find((e) => e.id === id)
    return row ? clone(row) : null
  }

  insert(entity: NewMealEntity): number {
    const id = useExplicitId(this.ctx, 'meal', entity.id) ?? takeNextId(this.ctx, 'meal')
    assertUniqueId(this.ctx, 'meal', id)
    const row: MealEntity = {
      id,
      eatenAt: entity.eatenAt,
      mealType: entity.mealType,
      imagePath: entity.imagePath ?? null,
      itemsJson: entity.itemsJson,
      kcalMid: entity.kcalMid ?? null,
      proteinG: entity.proteinG ?? null,
      fatG: entity.fatG ?? null,
      carbG: entity.carbG ?? null,
      fiberG: entity.fiberG ?? null,
      sodiumMg: entity.sodiumMg ?? null,
      source: entity.source,
      createdAt: entity.createdAt,
      updatedAt: entity.updatedAt ?? entity.createdAt
    }
    this.ctx.snapshot.tables.meal.push(row)
    this.ctx.markDirty()
    return id
  }

  update(entity: MealEntity): void {
    const list = this.ctx.snapshot.tables.meal
    const idx = list.findIndex((e) => e.id === entity.id)
    if (idx < 0) return
    list[idx] = clone(entity)
    this.ctx.markDirty()
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.meal
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.meal.length === 0) return
    this.ctx.snapshot.tables.meal = []
    this.ctx.markDirty()
  }
}

export class MemoryDao {
  constructor(private readonly ctx: DataContext) {}

  observeActive(): MemoryEntity[] {
    return this.ctx.snapshot.tables.memory
      .filter((e) => e.status === MEMORY_STATUS.ACTIVE)
      .map(clone)
      .sort((a, b) => byDesc(a.lastSeenAt, b.lastSeenAt) || byDesc(a.id, b.id))
  }

  allActive(): MemoryEntity[] {
    return this.observeActive()
  }

  all(): MemoryEntity[] {
    return this.ctx.snapshot.tables.memory.map(clone)
  }

  findSimilar(category: string, content: string): MemoryEntity | null {
    // 与 Android 一样不按 status 过滤：归档的记忆也能被重新提及。
    const row = this.ctx.snapshot.tables.memory.find((e) => e.category === category && e.content === content)
    return row ? clone(row) : null
  }

  findById(id: number): MemoryEntity | null {
    const row = this.ctx.snapshot.tables.memory.find((e) => e.id === id)
    return row ? clone(row) : null
  }

  insert(entity: NewMemoryEntity): number {
    const id = useExplicitId(this.ctx, 'memory', entity.id) ?? takeNextId(this.ctx, 'memory')
    assertUniqueId(this.ctx, 'memory', id)
    const row: MemoryEntity = {
      id,
      category: entity.category,
      content: entity.content,
      source: entity.source,
      firstSeenAt: entity.firstSeenAt,
      lastSeenAt: entity.lastSeenAt,
      mentions: entity.mentions ?? 1,
      status: entity.status ?? MEMORY_STATUS.ACTIVE
    }
    this.ctx.snapshot.tables.memory.push(row)
    this.ctx.markDirty()
    return id
  }

  update(entity: MemoryEntity): void {
    const list = this.ctx.snapshot.tables.memory
    const idx = list.findIndex((e) => e.id === entity.id)
    if (idx < 0) return
    list[idx] = clone(entity)
    this.ctx.markDirty()
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.memory
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.memory.length === 0) return
    this.ctx.snapshot.tables.memory = []
    this.ctx.markDirty()
  }
}

export class ConsultSessionDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): ConsultSessionEntity[] {
    return this.ctx.snapshot.tables.consult_session
      .map(clone)
      .sort((a, b) => Number(b.pinned) - Number(a.pinned) || byDesc(a.updatedAt, b.updatedAt) || byDesc(a.id, b.id))
  }

  all(): ConsultSessionEntity[] {
    return this.observeAll()
  }

  findById(id: number): ConsultSessionEntity | null {
    const row = this.ctx.snapshot.tables.consult_session.find((e) => e.id === id)
    return row ? clone(row) : null
  }

  insert(entity: NewConsultSessionEntity): number {
    const id = useExplicitId(this.ctx, 'consult_session', entity.id) ?? takeNextId(this.ctx, 'consult_session')
    assertUniqueId(this.ctx, 'consult_session', id)
    const row: ConsultSessionEntity = {
      id,
      title: entity.title,
      messagesJson: entity.messagesJson,
      createdAt: entity.createdAt,
      updatedAt: entity.updatedAt,
      pinned: entity.pinned ?? false
    }
    this.ctx.snapshot.tables.consult_session.push(row)
    this.ctx.markDirty()
    return id
  }

  update(entity: ConsultSessionEntity): void {
    const list = this.ctx.snapshot.tables.consult_session
    const idx = list.findIndex((e) => e.id === entity.id)
    if (idx < 0) return
    list[idx] = clone(entity)
    this.ctx.markDirty()
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.consult_session
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  setPinned(id: number, pinned: boolean): void {
    const row = this.ctx.snapshot.tables.consult_session.find((e) => e.id === id)
    if (!row) return
    row.pinned = pinned
    this.ctx.markDirty()
  }

  rename(id: number, title: string): void {
    const row = this.ctx.snapshot.tables.consult_session.find((e) => e.id === id)
    if (!row) return
    row.title = title
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.consult_session.length === 0) return
    this.ctx.snapshot.tables.consult_session = []
    this.ctx.markDirty()
  }
}

export class WaterDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): WaterEntity[] {
    return this.ctx.snapshot.tables.water_log
      .map(clone)
      .sort((a, b) => byDesc(a.at, b.at) || byDesc(a.id, b.id))
  }

  all(): WaterEntity[] {
    return this.observeAll()
  }

  observeBetween(startInclusive: number, endExclusive: number): WaterEntity[] {
    return this.observeAll().filter((e) => e.at >= startInclusive && e.at < endExclusive)
  }

  latest(): WaterEntity | null {
    const sorted = this.observeAll()
    return sorted.length ? sorted[0] : null
  }

  insert(entity: NewWaterEntity): number {
    const id = useExplicitId(this.ctx, 'water_log', entity.id) ?? takeNextId(this.ctx, 'water_log')
    assertUniqueId(this.ctx, 'water_log', id)
    this.ctx.snapshot.tables.water_log.push({ id, at: entity.at, ml: entity.ml })
    this.ctx.markDirty()
    return id
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.water_log
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.water_log.length === 0) return
    this.ctx.snapshot.tables.water_log = []
    this.ctx.markDirty()
  }
}

export class AiUsageDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): AiUsageEntity[] {
    return this.ctx.snapshot.tables.ai_usage
      .map(clone)
      .sort((a, b) => byDesc(a.createdAt, b.createdAt) || byDesc(a.id, b.id))
  }

  insert(e: NewAiUsageEntity): number {
    const id = useExplicitId(this.ctx, 'ai_usage', e.id) ?? takeNextId(this.ctx, 'ai_usage')
    assertUniqueId(this.ctx, 'ai_usage', id)
    const row: AiUsageEntity = {
      id,
      createdAt: e.createdAt,
      purpose: e.purpose,
      provider: e.provider,
      model: e.model,
      requests: e.requests,
      promptTokens: e.promptTokens,
      cacheHitTokens: e.cacheHitTokens,
      cacheMissTokens: e.cacheMissTokens,
      completionTokens: e.completionTokens,
      reasoningTokens: e.reasoningTokens,
      searchCalls: e.searchCalls,
      fetchCalls: e.fetchCalls,
      costYuan: e.costYuan,
      elapsedMs: e.elapsedMs,
      ok: e.ok,
      note: e.note
    }
    this.ctx.snapshot.tables.ai_usage.push(row)
    this.ctx.markDirty()
    return id
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.ai_usage.length === 0) return
    this.ctx.snapshot.tables.ai_usage = []
    this.ctx.markDirty()
  }
}

export class CustomFoodDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): CustomFoodEntity[] {
    return this.ctx.snapshot.tables.custom_food
      .map(clone)
      .sort((a, b) => byDesc(a.createdAt, b.createdAt) || a.id.localeCompare(b.id))
  }

  all(): CustomFoodEntity[] {
    return this.observeAll()
  }

  findByNormalizedName(normalizedName: string): CustomFoodEntity | null {
    const row = this.ctx.snapshot.tables.custom_food.find((e) => e.normalizedName === normalizedName)
    return row ? clone(row) : null
  }

  insert(entity: NewCustomFoodEntity): void {
    const row: CustomFoodEntity = {
      ...entity,
      source: entity.source ?? 'ai',
      confidence: entity.confidence ?? 0
    }
    const list = this.ctx.snapshot.tables.custom_food
    const idx = list.findIndex((e) => e.id === row.id)
    if (idx >= 0) list[idx] = clone(row)
    else list.push(clone(row))
    this.ctx.markDirty()
  }

  deleteById(id: string): void {
    const list = this.ctx.snapshot.tables.custom_food
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.custom_food.length === 0) return
    this.ctx.snapshot.tables.custom_food = []
    this.ctx.markDirty()
  }
}

export class CustomStandardDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): CustomStandardEntity[] {
    return this.ctx.snapshot.tables.custom_standard
      .map(clone)
      .sort((a, b) => byDesc(a.createdAt, b.createdAt) || a.code.localeCompare(b.code))
  }

  all(): CustomStandardEntity[] {
    return this.observeAll()
  }

  findByCode(code: string): CustomStandardEntity | null {
    const row = this.ctx.snapshot.tables.custom_standard.find((e) => e.code === code)
    return row ? clone(row) : null
  }

  insert(entity: NewCustomStandardEntity): void {
    const row: CustomStandardEntity = {
      ...entity,
      year: entity.year ?? '',
      kind: entity.kind ?? '',
      grades: entity.grades ?? '',
      howToPick: entity.howToPick ?? '',
      relatedJson: entity.relatedJson ?? '[]',
      sourcesJson: entity.sourcesJson ?? '[]'
    }
    const list = this.ctx.snapshot.tables.custom_standard
    const idx = list.findIndex((e) => e.code === row.code)
    if (idx >= 0) list[idx] = clone(row)
    else list.push(clone(row))
    this.ctx.markDirty()
  }

  deleteByCode(code: string): void {
    const list = this.ctx.snapshot.tables.custom_standard
    const idx = list.findIndex((e) => e.code === code)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.custom_standard.length === 0) return
    this.ctx.snapshot.tables.custom_standard = []
    this.ctx.markDirty()
  }
}

export class CustomGlycemicDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): CustomGlycemicEntity[] {
    return this.ctx.snapshot.tables.custom_gi
      .map(clone)
      .sort((a, b) => byDesc(a.createdAt, b.createdAt) || a.id.localeCompare(b.id))
  }

  all(): CustomGlycemicEntity[] {
    return this.observeAll()
  }

  insert(entity: NewCustomGlycemicEntity): void {
    const row: CustomGlycemicEntity = {
      ...entity,
      note: entity.note ?? '',
      source: entity.source ?? ''
    }
    const list = this.ctx.snapshot.tables.custom_gi
    const idx = list.findIndex((e) => e.id === row.id)
    if (idx >= 0) list[idx] = clone(row)
    else list.push(clone(row))
    this.ctx.markDirty()
  }

  deleteById(id: string): void {
    const list = this.ctx.snapshot.tables.custom_gi
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.custom_gi.length === 0) return
    this.ctx.snapshot.tables.custom_gi = []
    this.ctx.markDirty()
  }
}

export class BodyMetricDao {
  constructor(private readonly ctx: DataContext) {}

  observeAll(): BodyMetricEntity[] {
    return this.ctx.snapshot.tables.body_metric
      .map(clone)
      .sort((a, b) => byDesc(a.at, b.at) || byDesc(a.id, b.id))
  }

  all(): BodyMetricEntity[] {
    return this.observeAll()
  }

  insert(item: NewBodyMetricEntity): number {
    const id = useExplicitId(this.ctx, 'body_metric', item.id) ?? takeNextId(this.ctx, 'body_metric')
    const row: BodyMetricEntity = {
      id,
      kind: item.kind,
      value: item.value,
      second: item.second ?? null,
      at: item.at,
      note: item.note ?? ''
    }
    const list = this.ctx.snapshot.tables.body_metric
    const idx = list.findIndex((e) => e.id === id)
    if (idx >= 0) list[idx] = row
    else list.push(row)
    this.ctx.markDirty()
    return id
  }

  deleteById(id: number): void {
    const list = this.ctx.snapshot.tables.body_metric
    const idx = list.findIndex((e) => e.id === id)
    if (idx < 0) return
    list.splice(idx, 1)
    this.ctx.markDirty()
  }

  clearAll(): void {
    if (this.ctx.snapshot.tables.body_metric.length === 0) return
    this.ctx.snapshot.tables.body_metric = []
    this.ctx.markDirty()
  }
}

// ---------------------------------------------------------------------------
// AppDatabase
// ---------------------------------------------------------------------------

export interface AppDatabaseOptions {
  /** 默认 `nutrilens`；测试用独立库名隔离。 */
  databaseName?: string
  now?: () => number
}

/**
 * 内存同步数据库 + 异步 IndexedDB 快照。
 *
 * - `open()` 从 `snapshots/main` 加载整份快照到内存；没有则初始化空库。
 * - 所有 DAO 方法同步读写内存，返回数组/对象（不是 Promise），与 Kotlin Room DAO 同名。
 * - 每次写操作后 `markDirty()`，微任务里把整份快照 put 回 IndexedDB；
 *   多次写只落一次。`flush()` 等到全部落盘后返回（写失败会抛出）。
 * - 图片走单独的 `images` store（`ScanImageStore`），直接异步持久化，不进快照。
 */
export class AppDatabase {
  private readonly db: IDBPDatabase<NutriLensDB>
  private readonly databaseName: string
  private readonly instanceId = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
  private readonly now: () => number
  private snapshot: DataSnapshot
  private scheduled = false
  private dirty = false
  private writing = false
  private persistChain: Promise<void> = Promise.resolve()
  private lastError: unknown = null
  private closed = false
  private closing: Promise<void> | null = null
  private channel: BroadcastChannel | null = null
  private externalSyncListener: (() => void) | null = null

  readonly history: HistoryDao
  readonly meal: MealDao
  readonly memory: MemoryDao
  readonly consultSession: ConsultSessionDao
  readonly water: WaterDao
  readonly aiUsage: AiUsageDao
  readonly customFood: CustomFoodDao
  readonly customStandard: CustomStandardDao
  readonly customGlycemic: CustomGlycemicDao
  readonly bodyMetric: BodyMetricDao
  readonly reviewStore: MealReviewStore
  readonly images: ScanImageStore

  private constructor(
    db: IDBPDatabase<NutriLensDB>,
    databaseName: string,
    snapshot: DataSnapshot,
    now: () => number,
    imageOptions?: ScanImageStoreOptions
  ) {
    this.db = db
    this.databaseName = databaseName
    this.snapshot = snapshot
    this.now = now
    // snapshot 对象本身被原地修改（push/splice/字段赋值），引用在实例生命周期内保持不变。
    const context: DataContext = {
      snapshot,
      markDirty: () => this.schedulePersist()
    }
    this.history = new HistoryDao(context)
    this.meal = new MealDao(context)
    this.memory = new MemoryDao(context)
    this.consultSession = new ConsultSessionDao(context)
    this.water = new WaterDao(context)
    this.aiUsage = new AiUsageDao(context)
    this.customFood = new CustomFoodDao(context)
    this.customStandard = new CustomStandardDao(context)
    this.customGlycemic = new CustomGlycemicDao(context)
    this.bodyMetric = new BodyMetricDao(context)
    this.images = new ScanImageStore(db, imageOptions ?? { now })
    this.reviewStore = new MealReviewStore(snapshot.reviews)
    this.reviewStore.bindPersistence(() => {
      this.snapshot.reviews = this.reviewStore.toRecord()
      this.schedulePersist()
    })
    this.setupCrossTabChannel()
  }

  private setupCrossTabChannel(): void {
    if (typeof BroadcastChannel === 'undefined') return
    try {
      const ch = new BroadcastChannel(`nutrilens-db:${this.databaseName}`)
      ch.onmessage = (event: MessageEvent<{ type?: string; sender?: string; savedAt?: number }>) => {
        if (this.closed) return
        const msg = event.data
        if (!msg || msg.type !== 'snapshot-updated' || msg.sender === this.instanceId) return
        if (this.dirty || this.scheduled || this.writing) return
        void this.reloadFromDisk()
      }
      this.channel = ch
    } catch {
      this.channel = null
    }
  }

  private async reloadFromDisk(): Promise<void> {
    if (this.closed || this.dirty || this.scheduled || this.writing) return
    try {
      const raw = await this.db.get('snapshots', SNAPSHOT_KEY)
      if (this.closed || this.dirty || this.scheduled || this.writing) return
      const fresh = normalizeSnapshot(raw, this.now())
      if (fresh.savedAt <= this.snapshot.savedAt) return
      // 原地更新 snapshot 字段并同步 reviewStore，保持所有 DAO 持有的引用与点评缓存一致。
      this.snapshot.sequences = fresh.sequences
      this.snapshot.tables = fresh.tables
      this.snapshot.reviews = fresh.reviews
      this.snapshot.savedAt = fresh.savedAt
      this.reviewStore.replaceAll(fresh.reviews)
      this.externalSyncListener?.()
    } catch {
      // 跨页同步失败不影响当前页继续运行。
    }
  }

  /** 注册其他标签页写入落盘后的同步刷新回调。 */
  setExternalSyncListener(listener: (() => void) | null): void {
    this.externalSyncListener = listener
  }

  /**
   * 打开（或创建）本地数据库并加载快照。
   * 传同一 `databaseName` 会在刷新后读到上次持久化的数据。
   */
  static async open(options: AppDatabaseOptions & ScanImageStoreOptions = {}): Promise<AppDatabase> {
    const databaseName = options.databaseName ?? DATABASE_NAME
    const now = options.now ?? Date.now
    let openedDb: IDBPDatabase<NutriLensDB> | null = null
    const db = await openDB<NutriLensDB>(databaseName, 1, {
      upgrade(database) {
        if (!database.objectStoreNames.contains('snapshots')) database.createObjectStore('snapshots')
        if (!database.objectStoreNames.contains('images')) database.createObjectStore('images')
      },
      blocking() {
        openedDb?.close()
      },
      terminated() {
        // 浏览器异常回收连接（常见于 iOS 后台），后续写入会经 persistErrorListener 告警。
      }
    })
    openedDb = db
    const raw = await db.get('snapshots', SNAPSHOT_KEY)
    const snapshot = normalizeSnapshot(raw, now())
    return new AppDatabase(db, databaseName, snapshot, now, { now })
  }

  private persistErrorListener: ((error: unknown) => void) | null = null

  /** 最近一次落盘错误（由 `flush()` 抛出并清空）。 */
  get lastPersistError(): unknown {
    return this.lastError
  }

  /** 注册自动落盘失败时的告警回调，避免 IndexedDB 写盘失败静默吞掉。 */
  setPersistErrorListener(listener: ((error: unknown) => void) | null): void {
    this.persistErrorListener = listener
  }

  private schedulePersist(): void {
    this.dirty = true
    if (this.scheduled || this.closed) return
    this.scheduled = true
    queueMicrotask(() => {
      this.scheduled = false
      if (this.closed) return
      this.persistChain = this.persistChain
        .then(() => this.writePending())
        .catch((error: unknown) => {
          // 自动落盘失败时记录，等 `flush()` 抛给调用方并即时通知监听者；状态保持 dirty，下次写会重试整份快照。
          this.lastError = error
          this.persistErrorListener?.(error)
        })
    })
  }

  private async writePending(): Promise<void> {
    if (!this.dirty) return
    this.dirty = false
    this.writing = true
    const doPut = async (): Promise<void> => {
      this.snapshot.reviews = this.reviewStore.toRecord()
      this.snapshot.savedAt = this.now()
      await this.db.put('snapshots', this.snapshot, SNAPSHOT_KEY)
      this.lastError = null
      try {
        this.channel?.postMessage({
          type: 'snapshot-updated',
          sender: this.instanceId,
          savedAt: this.snapshot.savedAt
        })
      } catch {
        // 频道已关闭时忽略
      }
    }
    try {
      const locks = (globalThis as { navigator?: { locks?: { request?: (name: string, fn: () => Promise<void>) => Promise<void> } } }).navigator?.locks
      if (locks && typeof locks.request === 'function') {
        await locks.request(`nutrilens-db:${this.databaseName}`, doPut)
      } else {
        await doPut()
      }
    } catch (error) {
      this.dirty = true
      throw error
    } finally {
      this.writing = false
    }
  }

  /**
   * 等待所有已调度的写落盘。测试里写完后 `await db.flush()` 再 `open()` 另一个实例即可验证持久化。
   * 写失败时（例如 IndexedDB 配额不足）抛出；之后再次调用会重试。
   */
  async flush(): Promise<void> {
    for (;;) {
      if (this.scheduled) await Promise.resolve()
      await this.persistChain
      if (this.lastError) {
        const error = this.lastError
        this.lastError = null
        throw error
      }
      if (!this.dirty && !this.scheduled) return
      if (this.dirty && !this.scheduled) this.schedulePersist()
    }
  }

  /** 供备份/调试读取当前快照副本（不用于业务写入）。 */
  snapshotCopy(): DataSnapshot {
    return normalizeSnapshot(JSON.parse(JSON.stringify(this.snapshot)) as unknown, this.now())
  }

  async close(): Promise<void> {
    if (this.closed) return
    if (this.closing) return this.closing
    this.closing = (async () => {
      // 先关闭跨页频道阻断外部同步，再等待挂起写落盘，避免 flush 期间被外部快照冲掉。
      this.channel?.close()
      this.channel = null
      this.externalSyncListener = null
      await this.flush()
      this.closed = true
      this.persistErrorListener = null
      this.images.revokeAllDisplayUrls()
      this.db.close()
    })()
    return this.closing
  }

  /** 删除整个本地库（测试/清除全部数据用），不存在时忽略。 */
  static async destroy(databaseName: string = DATABASE_NAME): Promise<void> {
    await deleteDB(databaseName)
  }
}
