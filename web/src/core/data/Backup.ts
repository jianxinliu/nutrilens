/**
 * 备份与恢复（Android `Backup.kt` 的 Web 对照移植）。
 *
 * 归档结构完全沿用 Android：`backup.json`（format/version/exportedAt/...）+ `images/<文件名>`。
 * 导入为「追加」语义，按内容键去重；不删除现有数据。
 *
 * Web 差异（详见 CLAUDE.md）：
 * - Android 直接写/读文件流；Web 用 `Uint8Array`/`Blob`，整包在内存中处理（规模受解压上限约束）。
 * - 图片路径是 `images` store 的 key；导入的图片命名为 `scans/restored_<ms>_<原名>` 或
 *   `meals/restored_<ms>_<原名>`（Android 是绝对文件路径）。
 * - 不写「下载」目录：导出返回 `{ filename, blob }`，由调用方触发浏览器下载。
 * - 不参与备份的键（backup_dedupe_version 等）与 Android 相同。
 */
import { AppDatabase } from './AppDatabase'
import { BackupDedupe } from './BackupDedupe'
import { EndpointPolicy } from './EndpointPolicy'
import { ImagePaths } from './ImagePaths'
import { MealBackupCodec } from './MealBackupCodec'
import { basenameOfPath } from './ScanImageStore'
import { aiSettingsFields, type AiSettingsFields } from './AiSettings'
import { SETTINGS_KEYS, SettingsStore } from './SettingsStore'
import { readZip, writeZip, writeZipBlob, type ZipInputEntry } from './Zip'
import { BodyMetricKind } from '../engine/BodyMetrics'
import { EatingMethod } from '../engine/EatingMethod'
import type {
  AiUsageEntity,
  ConsultSessionEntity,
  HistoryEntity,
  MealEntity,
  MemoryEntity,
  WaterEntity
} from './Entities'
import type { StoredReview } from './MealReviewStore'

export const BACKUP_FORMAT = 'nutrilens-backup'
export const BACKUP_VERSION = 1
export const DEFAULT_BACKUP_FILE_NAME = 'nutrilens-backup.zip'
export const MAX_ENTRY_BYTES = 20 * 1024 * 1024
export const MAX_IMAGE_BYTES = 48 * 1024 * 1024
export const MAX_EXPANDED_BYTES = 4 * 1024 * 1024 * 1024
export const MAX_ENTRIES = 10_000
export const REVIEW_KEY_PATTERN = /^[0-9A-Za-z_-]{1,32}$/

export interface ExportCounts {
  history: number
  meals: number
  consults: number
  water: number
  memories: number
  usage: number
  customGi: number
  bodyMetrics: number
  customStandards: number
  reviews: number
}

export function exportCountsTotal(c: ExportCounts): number {
  return (
    c.history +
    c.meals +
    c.consults +
    c.water +
    c.memories +
    c.usage +
    c.customGi +
    c.bodyMetrics +
    c.customStandards +
    c.reviews
  )
}

export interface ExportImage {
  name: string
  file: Uint8Array
}

export interface ExportData {
  rootJson: string
  images: ExportImage[]
  counts: ExportCounts
}

export interface BackupStats {
  history: number
  memories: number
  meals: number
  images: number
  consults: number
  water: number
  customStandards: number
  customGi: number
  bodyMetrics: number
  skippedHistory: number
  skippedMeals: number
  skippedMemories: number
  skippedConsults: number
  skippedWater: number
  usage: number
  skippedUsage: number
}

export function emptyBackupStats(): BackupStats {
  return {
    history: 0,
    memories: 0,
    meals: 0,
    images: 0,
    consults: 0,
    water: 0,
    customStandards: 0,
    customGi: 0,
    bodyMetrics: 0,
    skippedHistory: 0,
    skippedMeals: 0,
    skippedMemories: 0,
    skippedConsults: 0,
    skippedWater: 0,
    usage: 0,
    skippedUsage: 0
  }
}

export interface ParsedArchive {
  rootJson: string
  /** 图片名（`images/` 前缀已去掉，可能是带路径的相对名）→ 字节。 */
  images: Map<string, Uint8Array>
  expandedBytes: number
}

export interface BackupExportOptions {
  /** 默认 true；界面应提示备份文件含 API Key 请勿外传。 */
  includeApiKey?: boolean
  /** >0 时只导出该时间之后有变化的记录（增量备份）。 */
  since?: number
  now?: number
}

export interface BackupExportResult {
  filename: string
  blob: Blob
  counts: ExportCounts
}

export class PurgeResult {
  constructor(
    readonly historyRemoved: number,
    readonly mealsRemoved: number,
    readonly memoriesRemoved: number,
    readonly consultsRemoved: number,
    readonly waterRemoved: number,
    readonly imagePaths: string[]
  ) {}

  get totalRemoved(): number {
    return this.historyRemoved + this.mealsRemoved + this.memoriesRemoved + this.consultsRemoved + this.waterRemoved
  }
}

export interface ImportedReview {
  dateKey: string
  signature: string
  createdAt: number
  text: string
}

// ---------------------------------------------------------------------------
// 小型类型安全的 JSON 读取（对应 Android 的 optString / optInt / optBoolean …）
// ---------------------------------------------------------------------------

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

function has(o: JsonObject, key: string): boolean {
  return Object.prototype.hasOwnProperty.call(o, key)
}

function optString(o: JsonObject, key: string, fallback = ''): string {
  const v = o[key]
  return typeof v === 'string' ? v : fallback
}

function optNumber(o: JsonObject, key: string, fallback = 0): number {
  const v = o[key]
  if (typeof v === 'number' && Number.isFinite(v)) return v
  if (typeof v === 'boolean') return v ? 1 : 0
  return fallback
}

function optBool(o: JsonObject, key: string, fallback: boolean): boolean {
  const v = o[key]
  return typeof v === 'boolean' ? v : fallback
}

/** 导出写的是布尔值，旧备份可能没有该字段；兼容布尔与数字两种写法（同 Android）。 */
export function isSampleFlag(raw: unknown): boolean {
  if (typeof raw === 'boolean') return raw
  if (typeof raw === 'number') return Math.trunc(raw) !== 0
  return false
}

/**
 * 决定哪些按天点评要写回本地：本地没有、或备份里的更新时间更晚。
 * 日期键只接受字母、数字、下划线与连字符，避免被拼成路径。
 */
export function mergeReviews(imported: ImportedReview[], existing: Record<string, StoredReview>): ImportedReview[] {
  return imported
    .filter((r) => REVIEW_KEY_PATTERN.test(r.dateKey) && r.text.trim().length > 0)
    .filter((r) => (existing[r.dateKey]?.createdAt ?? -1) < r.createdAt)
}

/** 备份里单图用 image，多图用 images 数组；二者并存时合并去重，保留顺序。 */
export function backupImageNames(o: JsonObject): string[] {
  const out = new Set<string>()
  const single = optString(o, 'image')
  if (single.trim().length > 0) out.add(single)
  const arr = o.images
  if (Array.isArray(arr)) {
    for (const v of arr) {
      if (typeof v === 'string' && v.trim().length > 0) out.add(v)
    }
  }
  return [...out]
}

function two(n: number): string {
  return String(n).padStart(2, '0')
}

/** `nutrilens-backup-YYYYMMDD-HHmmss.zip` / 增量 `nutrilens-增量-…zip`（本地时间）。 */
export function backupFileName(now: number, since: number): string {
  const d = new Date(now)
  const stamp = `${d.getFullYear()}${two(d.getMonth() + 1)}${two(d.getDate())}-${two(d.getHours())}${two(d.getMinutes())}${two(d.getSeconds())}`
  return since > 0 ? `nutrilens-增量-${stamp}.zip` : `nutrilens-backup-${stamp}.zip`
}

// ---------------------------------------------------------------------------
// 导出
// ---------------------------------------------------------------------------

async function readImageBytes(db: AppDatabase, path: string): Promise<Uint8Array | null> {
  const blob = await db.images.getBlob(path)
  if (!blob) return null
  return new Uint8Array(await blob.arrayBuffer())
}

/**
 * 收集要导出的数据（不写文件）。增量备份若 `counts.total == 0`，调用方可直接跳过写文件。
 * 字段顺序与 Android `Backup.collect` 一致。
 */
export async function collectBackup(
  db: AppDatabase,
  settings: SettingsStore,
  options: BackupExportOptions = {}
): Promise<ExportData> {
  const includeApiKey = options.includeApiKey ?? true
  const since = options.since ?? 0
  const now = options.now ?? Date.now()

  const history = db.history.observeAll().filter((h) => h.createdAt > since)
  const memories = db.memory.allActive().filter((m) => Math.max(m.firstSeenAt, m.lastSeenAt) > since)
  const meals = db.meal.observeAll().filter((m) => Math.max(m.createdAt, m.updatedAt) > since)
  const consults = db.consultSession.observeAll().filter((c) => c.updatedAt > since)
  const water = db.water.observeAll().filter((w) => w.at > since)
  const usage = db.aiUsage.observeAll().filter((u) => u.createdAt > since)
  const cfg = settings.aiSettings()

  const imageEntries = new Map<string, Uint8Array>()

  async function namesOf(imagePath: string | null): Promise<string[]> {
    const names: string[] = []
    for (const path of ImagePaths.parse(imagePath)) {
      const data = await readImageBytes(db, path)
      if (!data) continue
      const name = basenameOfPath(path)
      imageEntries.set(name, data)
      names.push(name)
    }
    return names
  }

  const historyArr: JsonObject[] = []
  for (const h of history) {
    const names = await namesOf(h.imagePath)
    const o: JsonObject = {
      createdAt: h.createdAt,
      title: h.title,
      rawText: h.rawText,
      verdictLevel: h.verdictLevel,
      verdictTitle: h.verdictTitle,
      verdictSummary: h.verdictSummary,
      energyKJ: h.energyKJ,
      sodiumMg: h.sodiumMg,
      sugarG: h.sugarG,
      kind: h.kind,
      subtitle: h.subtitle,
      isSample: h.isSample,
      source: h.source
    }
    if (names.length > 0) {
      o.image = names[0]
      if (names.length > 1) o.images = names
    }
    historyArr.push(o)
  }

  const memoryArr: JsonObject[] = memories.map((m) => ({
    category: m.category,
    content: m.content,
    source: m.source,
    firstSeenAt: m.firstSeenAt,
    lastSeenAt: m.lastSeenAt,
    mentions: m.mentions
  }))

  const mealArr: JsonObject[] = []
  for (const meal of meals) {
    const names = await namesOf(meal.imagePath)
    mealArr.push(JSON.parse(MealBackupCodec.encode(meal, names)) as JsonObject)
  }

  const consultArr: JsonObject[] = consults.map((c) => ({
    title: c.title,
    messagesJson: c.messagesJson,
    createdAt: c.createdAt,
    updatedAt: c.updatedAt,
    pinned: c.pinned
  }))

  const waterArr: JsonObject[] = water.map((w) => ({ at: w.at, ml: w.ml }))

  const usageArr: JsonObject[] = usage.map((u) => ({
    createdAt: u.createdAt,
    purpose: u.purpose,
    provider: u.provider,
    model: u.model,
    requests: u.requests,
    promptTokens: u.promptTokens,
    cacheHitTokens: u.cacheHitTokens,
    cacheMissTokens: u.cacheMissTokens,
    completionTokens: u.completionTokens,
    reasoningTokens: u.reasoningTokens,
    searchCalls: u.searchCalls,
    fetchCalls: u.fetchCalls,
    costYuan: u.costYuan ?? null,
    elapsedMs: u.elapsedMs,
    ok: u.ok,
    note: u.note
  }))

  const settingsObj: JsonObject = {
    provider: cfg.provider,
    baseUrl: cfg.baseUrl,
    model: cfg.model,
    temperature: cfg.temperature,
    maxTokens: cfg.maxTokens,
    thinking: cfg.thinking,
    showThinking: cfg.showThinking,
    answerStyle: cfg.answerStyle,
    webSearch: cfg.webSearch,
    aiRecognition: cfg.aiRecognition,
    language: cfg.language,
    customPrompt: cfg.customPrompt
  }
  if (includeApiKey) settingsObj.apiKey = cfg.apiKey
  Object.assign(
    settingsObj,
    {
      themeMode: settings.themeMode(),
      fontSize: settings.fontSize(),
      visualStyle: settings.visualStyle(),
      syncLauncherIcon: settings.syncLauncherIcon(),
      memoryEnabled: settings.memoryEnabled(),
      waterCupMl: settings.waterCupMl(),
      dietSchoolId: settings.dietSchoolId(),
      eatingMethodId: settings.eatingMethodId(),
      eatingWindowStartHour: settings.eatingWindowStartHour(),
      eatingWindowStartMinutes: settings.eatingWindowStartMinutes(),
      eatingCutoffMinutes: settings.eatingCutoffMinutes(),
      historyTags: settings.historyTags(),
      profileIntroDone: settings.profileIntroDone(),
      memoryConsentAsked: settings.memoryConsentAsked(),
      memoryTidyAt: settings.memoryLastTidyAt(),
      memoryTidySummary: settings.memoryTidySummary(),
      lastBackupAt: settings.lastBackupAt(),
      backupPromptedAt: settings.backupPromptedAt(),
      weekReportShownAt: settings.lastWeekReportShownAt()
    } satisfies Record<string, unknown>
  )

  const standards = since > 0 ? db.customStandard.all().filter((c) => c.createdAt > since) : db.customStandard.all()
  const standardArr: JsonObject[] = standards.map((c) => ({
    code: c.code,
    year: c.year,
    title: c.title,
    category: c.category,
    kind: c.kind,
    scope: c.scope,
    keyPointsJson: c.keyPointsJson,
    grades: c.grades,
    howToPick: c.howToPick,
    relatedJson: c.relatedJson,
    sourcesJson: c.sourcesJson,
    createdAt: c.createdAt
  }))

  const reviewArr: JsonObject[] = []
  for (const [dateKey, r] of Object.entries(db.reviewStore.allDays())) {
    if (r.createdAt > since) reviewArr.push({ dateKey, signature: r.signature, createdAt: r.createdAt, text: r.text })
  }

  const giArr: JsonObject[] = db.customGlycemic
    .all()
    .filter((g) => g.createdAt > since)
    .map((g) => ({
      id: g.id,
      name: g.name,
      category: g.category,
      gi: g.gi,
      note: g.note,
      source: g.source,
      createdAt: g.createdAt
    }))

  const bodyArr: JsonObject[] = db.bodyMetric
    .all()
    .filter((b) => b.at > since)
    .map((b) => {
      const o: JsonObject = { kind: b.kind, value: b.value }
      if (b.second !== null && b.second !== undefined) o.second = b.second
      o.at = b.at
      o.note = b.note
      return o
    })

  const root = {
    format: BACKUP_FORMAT,
    version: BACKUP_VERSION,
    exportedAt: now,
    incremental: since > 0,
    since,
    history: historyArr,
    meals: mealArr,
    consults: consultArr,
    water: waterArr,
    memories: memoryArr,
    usage: usageArr,
    reviews: reviewArr,
    settings: settingsObj,
    customStandards: standardArr,
    customGi: giArr,
    bodyMetrics: bodyArr
  }

  const images: ExportImage[] = [...imageEntries.entries()].map(([name, file]) => ({ name, file }))
  return {
    rootJson: JSON.stringify(root),
    images,
    counts: {
      history: historyArr.length,
      meals: mealArr.length,
      consults: consultArr.length,
      water: waterArr.length,
      memories: memoryArr.length,
      usage: usageArr.length,
      customGi: giArr.length,
      bodyMetrics: bodyArr.length,
      customStandards: standardArr.length,
      reviews: reviewArr.length
    }
  }
}

/** 打包成 zip（STORE）：`backup.json` + `images/<name>`。 */
export function packBackup(data: ExportData, now: number = Date.now()): Uint8Array {
  const entries: ZipInputEntry[] = [{ name: 'backup.json', data: new TextEncoder().encode(data.rootJson) }]
  for (const image of data.images) {
    entries.push({ name: `images/${image.name}`, data: image.file })
  }
  return writeZip(entries, new Date(now))
}

/** 完整/增量导出入口：返回可直接交给下载/文件分享的 Blob 与文件名。 */
export async function exportBackup(
  db: AppDatabase,
  settings: SettingsStore,
  options: BackupExportOptions = {}
): Promise<BackupExportResult> {
  const since = options.since ?? 0
  const now = options.now ?? Date.now()
  const data = await collectBackup(db, settings, { ...options, since, now })
  const entries: ZipInputEntry[] = [{ name: 'backup.json', data: new TextEncoder().encode(data.rootJson) }]
  for (const image of data.images) {
    entries.push({ name: `images/${image.name}`, data: image.file })
  }
  return {
    filename: backupFileName(now, since),
    blob: writeZipBlob(entries, new Date(now)),
    counts: data.counts
  }
}

// ---------------------------------------------------------------------------
// 读取归档
// ---------------------------------------------------------------------------

/**
 * 解析归档：校验条目数/单项大小/解压总量，取 `backup.json` 与 `images/*`。
 * 其余条目只计入限额后跳过。找不到 backup.json 抛错。
 */
export async function readArchive(input: Uint8Array | Blob): Promise<ParsedArchive> {
  const bytes = input instanceof Blob ? new Uint8Array(await input.arrayBuffer()) : input
  const entries = await readZip(bytes, {
    maxEntries: MAX_ENTRIES,
    maxExpandedBytes: MAX_EXPANDED_BYTES,
    maxEntryBytes: (name) =>
      name.startsWith('images/') && name.slice('images/'.length).trim().length > 0 ? MAX_IMAGE_BYTES : MAX_ENTRY_BYTES
  })
  if (entries.length > MAX_ENTRIES) throw new Error(`备份文件条目过多（最多 ${MAX_ENTRIES} 个）`)

  let rootJson: string | null = null
  const images = new Map<string, Uint8Array>()
  let expanded = 0
  const account = (n: number): void => {
    expanded += n
    if (expanded > MAX_EXPANDED_BYTES) throw new Error('备份解压后超过限制')
  }

  for (const entry of entries) {
    const name = entry.name
    if (name === 'backup.json') {
      if (entry.data.length > MAX_ENTRY_BYTES) throw new Error('备份内容超过 20 MB 限制')
      account(entry.data.length)
      rootJson = new TextDecoder('utf-8').decode(entry.data)
    } else if (name.startsWith('images/')) {
      const imageName = name.slice('images/'.length).trim()
      if (imageName.length > 0) {
        if (entry.data.length > MAX_IMAGE_BYTES) throw new Error('备份内容超过 48 MB 限制')
        account(entry.data.length)
        // 与 Android 一致：同名的图片后者覆盖（Android 以 basename 落盘）。
        images.set(imageName, entry.data)
      } else {
        if (entry.data.length > MAX_ENTRY_BYTES) throw new Error('备份内容超过 20 MB 限制')
        account(entry.data.length)
      }
    } else {
      if (entry.data.length > MAX_ENTRY_BYTES) throw new Error('备份内容超过 20 MB 限制')
      account(entry.data.length)
    }
  }
  if (rootJson === null) throw new Error('不是有效的备份文件：缺少 backup.json')
  return { rootJson, images, expandedBytes: expanded }
}

// ---------------------------------------------------------------------------
// 导入
// ---------------------------------------------------------------------------

function parseRoot(archive: ParsedArchive): JsonObject {
  let raw: unknown
  try {
    raw = JSON.parse(archive.rootJson)
  } catch {
    throw new Error('不是有效的备份文件：backup.json 不是合法 JSON')
  }
  const obj = asObject(raw)
  if (!obj) throw new Error('不是有效的备份文件：backup.json 不是对象')
  if (obj.format !== BACKUP_FORMAT) throw new Error('不是本应用的备份文件')
  if (optNumber(obj, 'version', 0) > BACKUP_VERSION) throw new Error('备份文件版本过新，请先升级应用')
  return obj
}

/**
 * 从已解析的归档恢复（追加语义；内容键去重）。图片立即写入 `images` store，
 * 路径为 `scans/restored_<ms>_<原名>` / `meals/restored_<ms>_<原名>`。
 */
export async function importArchive(
  db: AppDatabase,
  settings: SettingsStore,
  archive: ParsedArchive,
  now: number = Date.now()
): Promise<BackupStats> {
  const obj = parseRoot(archive)
  const stats = emptyBackupStats()
  const restoredImages = new Map<string, string>()

  async function restoreImage(name: string | null, subdirectory: 'scans' | 'meals'): Promise<string | null> {
    if (name === null || name.trim().length === 0) return null
    const cacheKey = `${subdirectory}/${name}`
    const cached = restoredImages.get(cacheKey)
    if (cached) return cached
    const source = archive.images.get(name)
    if (!source) return null
    const lower = name.toLowerCase()
    const mime = lower.endsWith('.png')
      ? 'image/png'
      : lower.endsWith('.webp')
        ? 'image/webp'
        : lower.endsWith('.gif')
          ? 'image/gif'
          : 'image/jpeg'
    const path = await db.images.saveRestoredImage(name, subdirectory, new Blob([source as BlobPart], { type: mime }))
    restoredImages.set(cacheKey, path)
    return path
  }

  // ---- history ----
  const existingHistoryKeys = new Set(
    db.history.all().map((h) => (h.isSample ? BackupDedupe.sampleHistoryKey(h.kind, h.title, h.rawText) : BackupDedupe.historyKeyOf(h)))
  )
  const historyArr = Array.isArray(obj.history) ? obj.history : []
  for (const item of historyArr) {
    const o = asObject(item)
    if (!o) continue
    const createdAt = optNumber(o, 'createdAt', 0)
    const title = optString(o, 'title')
    const rawText = optString(o, 'rawText')
    const kind = optString(o, 'kind', 'nutrition')
    const isSample = isSampleFlag(o.isSample)
    const key = isSample ? BackupDedupe.sampleHistoryKey(kind, title, rawText) : BackupDedupe.historyKey(createdAt, kind, title, rawText)
    if (existingHistoryKeys.has(key)) {
      stats.skippedHistory++
      continue
    }
    const restoredPaths = (await Promise.all(backupImageNames(o).map((n) => restoreImage(n, 'scans')))).filter(
      (p): p is string => p !== null
    )
    stats.images += restoredPaths.length
    db.history.insert({
      createdAt,
      title,
      rawText,
      verdictLevel: optString(o, 'verdictLevel', 'unknown'),
      verdictTitle: optString(o, 'verdictTitle'),
      verdictSummary: optString(o, 'verdictSummary'),
      energyKJ: optNumber(o, 'energyKJ', 0),
      sodiumMg: optNumber(o, 'sodiumMg', 0),
      sugarG: optNumber(o, 'sugarG', 0),
      imagePath: ImagePaths.join(restoredPaths),
      kind,
      subtitle: optString(o, 'subtitle'),
      isSample,
      source: optString(o, 'source')
    })
    existingHistoryKeys.add(key)
    stats.history++
  }

  // ---- meals ----
  const existingMeals = db.meal.all()
  const existingMealKeys = new Set(existingMeals.map((m) => BackupDedupe.mealKeyOf(m)))
  const existingByIdentity = new Map(existingMeals.map((m) => [BackupDedupe.mealIdentityKeyOf(m), m]))
  const mealArr = Array.isArray(obj.meals) ? obj.meals : []
  for (const item of mealArr) {
    const o = asObject(item)
    if (!o) continue
    // 先在内存中解码并判断去重/更新，不提前落盘图片，防止跳过时留下孤立文件。
    let parsed: MealEntity
    try {
      parsed = MealBackupCodec.decode(JSON.stringify(o), null)
    } catch {
      continue
    }
    const exactKey = BackupDedupe.mealKeyOf(parsed)
    if (existingMealKeys.has(exactKey)) {
      stats.skippedMeals++
      continue
    }
    const identityKey = BackupDedupe.mealIdentityKeyOf(parsed)
    const matchedExisting = existingByIdentity.get(identityKey)
    if (matchedExisting) {
      const existingRev = Math.max(matchedExisting.createdAt, matchedExisting.updatedAt)
      const importedRev = Math.max(parsed.createdAt, parsed.updatedAt)
      if (importedRev > existingRev) {
        let imagePath = matchedExisting.imagePath
        if (imagePath === null) {
          const paths = (await Promise.all(backupImageNames(o).map((n) => restoreImage(n, 'meals')))).filter(
            (p): p is string => p !== null
          )
          stats.images += paths.length
          imagePath = ImagePaths.join(paths)
        }
        const updated: MealEntity = { ...parsed, id: matchedExisting.id, imagePath }
        db.meal.update(updated)
        existingMealKeys.add(exactKey)
        existingByIdentity.set(identityKey, updated)
        stats.meals++
      } else {
        stats.skippedMeals++
      }
      continue
    }
    const restoredPaths = (await Promise.all(backupImageNames(o).map((n) => restoreImage(n, 'meals')))).filter(
      (p): p is string => p !== null
    )
    stats.images += restoredPaths.length
    const inserted: MealEntity = { ...parsed, id: 0, imagePath: ImagePaths.join(restoredPaths) }
    const newId = db.meal.insert(inserted)
    existingMealKeys.add(exactKey)
    existingByIdentity.set(identityKey, { ...inserted, id: newId })
    stats.meals++
  }

  // ---- consults ----
  const existingConsultKeys = new Set(db.consultSession.all().map((c) => BackupDedupe.consultKeyOf(c)))
  const consultArr = Array.isArray(obj.consults) ? obj.consults : []
  for (const item of consultArr) {
    const o = asObject(item)
    if (!o) continue
    const json = optString(o, 'messagesJson')
    if (json.trim().length === 0) continue
    const titleRaw = optString(o, 'title')
    const title = titleRaw.trim().length === 0 ? '历史对话' : titleRaw
    const createdAt = optNumber(o, 'createdAt', now)
    const key = BackupDedupe.consultKey(createdAt, title, json)
    if (existingConsultKeys.has(key)) {
      stats.skippedConsults++
      continue
    }
    existingConsultKeys.add(key)
    try {
      db.consultSession.insert({
        title,
        messagesJson: json,
        createdAt,
        updatedAt: optNumber(o, 'updatedAt', now),
        pinned: Boolean(o.pinned)
      })
      stats.consults++
    } catch {
      // 与 Android runCatching 一致：单条坏数据不打断导入，只是不计入成功数。
    }
  }

  // ---- water ----
  const existingWaterKeys = new Set(db.water.all().map((w) => BackupDedupe.waterKeyOf(w)))
  const waterArr = Array.isArray(obj.water) ? obj.water : []
  for (const item of waterArr) {
    const o = asObject(item)
    if (!o) continue
    const ml = optNumber(o, 'ml', 0)
    if (ml <= 0) continue
    const at = optNumber(o, 'at', now)
    const key = BackupDedupe.waterKey(at, ml)
    if (existingWaterKeys.has(key)) {
      stats.skippedWater++
      continue
    }
    existingWaterKeys.add(key)
    try {
      db.water.insert({ at, ml })
      stats.water++
    } catch {
      // 单条坏数据不打断导入。
    }
  }

  // ---- memories ----
  const existingMemoryKeys = new Set(db.memory.all().map((m) => BackupDedupe.memoryKeyOf(m)))
  const memoryArr = Array.isArray(obj.memories) ? obj.memories : []
  for (const item of memoryArr) {
    const o = asObject(item)
    if (!o) continue
    const content = optString(o, 'content').trim()
    if (content.length === 0) continue
    const category = optString(o, 'category', 'knowledge')
    const key = BackupDedupe.memoryKey(category, content)
    if (existingMemoryKeys.has(key)) {
      stats.skippedMemories++
      continue
    }
    existingMemoryKeys.add(key)
    try {
      db.memory.insert({
        category,
        content,
        source: optString(o, 'source', 'backup'),
        firstSeenAt: optNumber(o, 'firstSeenAt', now),
        lastSeenAt: optNumber(o, 'lastSeenAt', now),
        mentions: optNumber(o, 'mentions', 1)
      })
      stats.memories++
    } catch {
      // 单条坏数据不打断导入。
    }
  }

  // ---- usage ----
  const existingUsageKeys = new Set(db.aiUsage.observeAll().map((u) => BackupDedupe.usageKeyOf(u)))
  const usageArr = Array.isArray(obj.usage) ? obj.usage : []
  for (const item of usageArr) {
    const o = asObject(item)
    if (!o) continue
    const createdAt = optNumber(o, 'createdAt', 0)
    if (createdAt <= 0) continue
    const purpose = optString(o, 'purpose')
    const requests = optNumber(o, 'requests', 1)
    const key = BackupDedupe.usageKey(createdAt, purpose, requests)
    if (existingUsageKeys.has(key)) {
      stats.skippedUsage++
      continue
    }
    existingUsageKeys.add(key)
    const rawCost = o.costYuan
    const costYuan = rawCost === null || rawCost === undefined ? null : optNumber(o, 'costYuan', 0)
    try {
      const usage: Omit<AiUsageEntity, 'id'> = {
        createdAt,
        purpose,
        provider: optString(o, 'provider'),
        model: optString(o, 'model'),
        requests,
        promptTokens: optNumber(o, 'promptTokens', 0),
        cacheHitTokens: optNumber(o, 'cacheHitTokens', 0),
        cacheMissTokens: optNumber(o, 'cacheMissTokens', 0),
        completionTokens: optNumber(o, 'completionTokens', 0),
        reasoningTokens: optNumber(o, 'reasoningTokens', 0),
        searchCalls: optNumber(o, 'searchCalls', 0),
        fetchCalls: optNumber(o, 'fetchCalls', 0),
        costYuan,
        elapsedMs: optNumber(o, 'elapsedMs', 0),
        ok: optBool(o, 'ok', true),
        note: optString(o, 'note')
      }
      db.aiUsage.insert(usage)
      stats.usage++
    } catch {
      // 单条坏数据不打断导入。
    }
  }

  // ---- settings ----
  const s = asObject(obj.settings)
  if (s) {
    const current = settings.aiSettings()
    const importedBaseUrl = optString(s, 'baseUrl', current.baseUrl)
    const destination = EndpointPolicy.merge(
      { provider: current.provider, baseUrl: current.baseUrl, model: current.model, apiKey: current.apiKey },
      {
        provider: optString(s, 'provider', current.provider),
        baseUrl: importedBaseUrl,
        model: optString(s, 'model', current.model),
        apiKey: optString(s, 'apiKey')
      }
    )
    const next: AiSettingsFields = {
      ...aiSettingsFields(current),
      provider: destination.provider,
      baseUrl: destination.baseUrl,
      model: destination.model,
      apiKey: destination.apiKey,
      temperature: optNumber(s, 'temperature', current.temperature),
      maxTokens: optNumber(s, 'maxTokens', current.maxTokens),
      thinking: optString(s, 'thinking', current.thinking),
      showThinking: optBool(s, 'showThinking', current.showThinking),
      answerStyle: optString(s, 'answerStyle', current.answerStyle),
      webSearch: optBool(s, 'webSearch', current.webSearch),
      aiRecognition: optBool(s, 'aiRecognition', current.aiRecognition),
      language: optString(s, 'language', current.language),
      customPrompt: optString(s, 'customPrompt', current.customPrompt)
    }
    settings.setAiSettings(next)
    const themeMode = optString(s, 'themeMode')
    if (themeMode.trim().length > 0) settings.setThemeMode(themeMode)
    const fontSize = optString(s, 'fontSize')
    if (fontSize.trim().length > 0) settings.setFontSize(fontSize)
    const visualStyle = optString(s, 'visualStyle')
    if (visualStyle.trim().length > 0) settings.setVisualStyle(visualStyle)
    if (has(s, 'syncLauncherIcon')) settings.setSyncLauncherIcon(optBool(s, 'syncLauncherIcon', false))
    // 旧备份没有这几项，缺失时保留本机设置，不要覆盖成默认值。
    if (has(s, 'memoryEnabled')) settings.setMemoryEnabled(optBool(s, 'memoryEnabled', false))
    if (has(s, 'waterCupMl')) {
      const ml = optNumber(s, 'waterCupMl', 0)
      if (ml > 0) settings.setWaterCupMl(ml)
    }
    const dietSchoolId = optString(s, 'dietSchoolId')
    if (dietSchoolId.trim().length > 0) settings.setDietSchoolId(dietSchoolId)
    const eatingMethodId = optString(s, 'eatingMethodId')
    if (eatingMethodId.trim().length > 0) settings.setEatingMethodId(EatingMethod.resolveId(eatingMethodId))
    if (has(s, 'eatingWindowStartMinutes')) {
      const m = optNumber(s, 'eatingWindowStartMinutes', -1)
      if (m >= 0 && m < 24 * 60) settings.setEatingWindowStartMinutes(m)
    } else if (has(s, 'eatingWindowStartHour')) {
      const h = optNumber(s, 'eatingWindowStartHour', -1)
      if (h >= 0 && h <= 23) settings.setEatingWindowStartHour(h)
    }
    if (has(s, 'eatingCutoffMinutes')) {
      const c = optNumber(s, 'eatingCutoffMinutes', -1)
      if (c >= 15 * 60 && c <= 23 * 60 + 30) settings.setEatingCutoffMinutes(c)
    }
    if (s.historyTags && typeof s.historyTags === 'object' && !Array.isArray(s.historyTags)) {
      const merged = { ...settings.historyTags() }
      for (const [k, v] of Object.entries(s.historyTags as Record<string, unknown>)) {
        if (v === 'fav' || v === 'avoid') merged[k] = v
      }
      settings.setHistoryTags(merged)
    }
    if (has(s, 'profileIntroDone')) settings.setProfileIntroDone(optBool(s, 'profileIntroDone', false))
    const importedNickname = optString(s, 'userNickname').trim()
    if (importedNickname.length > 0 && settings.userNickname().trim().length === 0) {
      settings.setUserNickname(importedNickname)
    }
    const importedHealthProfile = optString(s, 'healthProfileJson').trim()
    if (importedHealthProfile.length > 0 && settings.healthProfileJson().trim().length === 0) {
      settings.setHealthProfileJson(importedHealthProfile)
    }
    const importedExperiment = optString(s, 'weeklyExperimentJson').trim()
    if (importedExperiment.length > 0 && settings.weeklyExperimentJson().trim().length === 0) {
      settings.setWeeklyExperimentJson(importedExperiment)
    }
    if (has(s, 'memoryConsentAsked')) settings.setMemoryConsentAsked(optBool(s, 'memoryConsentAsked', false))
    if (has(s, 'memoryTidySummary') || has(s, 'memoryTidyAt')) {
      settings.setMemoryTidy(optNumber(s, 'memoryTidyAt', 0), optString(s, 'memoryTidySummary'))
    }
    const localLastBackup = settings.lastBackupAt()
    const importedLastBackup = optNumber(s, 'lastBackupAt', 0)
    if (importedLastBackup > localLastBackup) settings.setLastBackupAt(importedLastBackup)
    settings.setBackupPromptedAt(Math.max(settings.backupPromptedAt(), optNumber(s, 'backupPromptedAt', 0)))
    settings.setLastWeekReportShownAt(
      Math.max(settings.lastWeekReportShownAt(), optNumber(s, 'weekReportShownAt', 0))
    )
  }

  // ---- 按天点评 ----
  if (Array.isArray(obj.reviews)) {
    const imported: ImportedReview[] = []
    for (const item of obj.reviews) {
      const o = asObject(item)
      if (!o) continue
      imported.push({
        dateKey: optString(o, 'dateKey'),
        signature: optString(o, 'signature'),
        createdAt: optNumber(o, 'createdAt', 0),
        text: optString(o, 'text')
      })
    }
    for (const r of mergeReviews(imported, db.reviewStore.allDays())) {
      try {
        db.reviewStore.saveDay(r.dateKey, { text: r.text, signature: r.signature, createdAt: r.createdAt })
      } catch {
        // 坏日期键/存储异常不打断导入。
      }
    }
  }

  // ---- customStandards ----
  if (Array.isArray(obj.customStandards)) {
    for (const item of obj.customStandards) {
      const o = asObject(item)
      if (!o) continue
      const code = optString(o, 'code')
      if (code.trim().length === 0) continue
      const title = optString(o, 'title')
      if (title.trim().length === 0) continue
      db.customStandard.insert({
        code,
        year: optString(o, 'year'),
        title,
        category: optString(o, 'category'),
        kind: optString(o, 'kind', '国家标准'),
        scope: optString(o, 'scope'),
        keyPointsJson: optString(o, 'keyPointsJson', '[]'),
        grades: optString(o, 'grades'),
        howToPick: optString(o, 'howToPick'),
        relatedJson: optString(o, 'relatedJson', '[]'),
        sourcesJson: optString(o, 'sourcesJson', '[]'),
        createdAt: optNumber(o, 'createdAt', now)
      })
      stats.customStandards++
    }
  }

  // ---- customGi ----
  if (Array.isArray(obj.customGi)) {
    for (const item of obj.customGi) {
      const o = asObject(item)
      if (!o) continue
      const id = optString(o, 'id')
      if (id.trim().length === 0) continue
      const name = optString(o, 'name')
      if (name.trim().length === 0) continue
      const gi = optNumber(o, 'gi', 0)
      if (gi <= 0 || gi > 110) continue
      db.customGlycemic.insert({
        id,
        name,
        category: optString(o, 'category', '其他'),
        gi,
        note: optString(o, 'note'),
        source: optString(o, 'source'),
        createdAt: optNumber(o, 'createdAt', now)
      })
      stats.customGi++
    }
  }

  // ---- bodyMetrics ----
  const bodyMetricKey = (kind: string, value: number, second: number | null, at: number, note: string): string =>
    `${kind}|${value}|${second ?? ''}|${at}|${note.trim()}`
  const existingBodyKeys = new Set(
    db.bodyMetric.all().map((b) => bodyMetricKey(b.kind, b.value, b.second, b.at, b.note))
  )
  if (Array.isArray(obj.bodyMetrics)) {
    for (const item of obj.bodyMetrics) {
      const o = asObject(item)
      if (!o) continue
      const kind = BodyMetricKind.fromKey(optString(o, 'kind'))
      if (kind === null) continue
      const value = optNumber(o, 'value', 0)
      if (!Number.isFinite(value) || value <= 0) continue
      let second: number | null = null
      if (has(o, 'second')) {
        const n = optNumber(o, 'second', 0)
        if (Number.isFinite(n) && n > 0) second = n
      }
      if (kind === BodyMetricKind.BLOOD_PRESSURE && second === null) continue
      const kindKey = BodyMetricKind.key(kind)
      const at = optNumber(o, 'at', now)
      const note = optString(o, 'note')
      const key = bodyMetricKey(kindKey, value, second, at, note)
      if (existingBodyKeys.has(key)) continue
      existingBodyKeys.add(key)
      db.bodyMetric.insert({
        kind: kindKey,
        value,
        second,
        at,
        note
      })
      stats.bodyMetrics++
    }
  }

  return stats
}

/** 从 `Uint8Array`/`Blob` 恢复：先按限额解归档，再走 importArchive。 */
export async function importBackup(
  db: AppDatabase,
  settings: SettingsStore,
  input: Uint8Array | Blob,
  now: number = Date.now()
): Promise<BackupStats> {
  const archive = await readArchive(input)
  return importArchive(db, settings, archive, now)
}

/**
 * 清理库里内容键重复的识别/餐食/记忆/咨询/饮水，保留 id 更小的一条。
 * 返回删除条数与「可删的本地图片路径」（由调用方 `db.images.deleteAll(paths)`）。
 */
export function purgeDuplicateRecords(db: AppDatabase): PurgeResult {
  const histories = db.history.all()
  const historyDupes = new Set(BackupDedupe.duplicateHistoryIds(histories))
  const historyPaths = histories
    .filter((h) => historyDupes.has(h.id))
    .flatMap((h) => ImagePaths.parse(h.imagePath))
  for (const id of historyDupes) db.history.deleteById(id)

  const meals = db.meal.all()
  const mealDupes = new Set(BackupDedupe.duplicateMealIds(meals))
  const mealPaths = meals.filter((m) => mealDupes.has(m.id)).flatMap((m) => ImagePaths.parse(m.imagePath))
  for (const id of mealDupes) db.meal.deleteById(id)

  const memoryDupes = BackupDedupe.duplicateMemoryIds(db.memory.all())
  for (const id of memoryDupes) db.memory.deleteById(id)

  const consultDupes = BackupDedupe.duplicateConsultIds(db.consultSession.all())
  for (const id of consultDupes) db.consultSession.deleteById(id)

  const waterDupes = BackupDedupe.duplicateWaterIds(db.water.all())
  for (const id of waterDupes) db.water.deleteById(id)

  return new PurgeResult(
    historyDupes.size,
    mealDupes.size,
    memoryDupes.length,
    consultDupes.length,
    waterDupes.length,
    [...historyPaths, ...mealPaths].filter((p) => p.trim().length > 0)
  )
}

export { SETTINGS_KEYS }
