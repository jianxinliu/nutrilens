/* [INPUT]: 依赖 AppDatabase、SettingsStore、Backup 的 collectBackup/importArchive/backupImageNames */
/* [OUTPUT]: 导出 CloudSync（fetchCloudStatus、pushCloudSync、pullCloudSync）及状态/进度类型 */
/* [POS]: core/data 的私有 Cloudflare R2 增量云同步客户端：图片按文件名去重增量传、快照保留历史、恢复走追加去重 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/data/CLAUDE.md */

import type { AppDatabase } from './AppDatabase'
import type { SettingsStore } from './SettingsStore'
import {
  backupImageNames,
  collectBackup,
  importArchive,
  type BackupStats,
  type ExportCounts,
} from './Backup'

export type SyncFetcher = (input: string, init?: RequestInit) => Promise<Response>

export interface CloudSyncStatus {
  profile?: string
  hasSnapshot: boolean
  snapshotBytes: number
  exportedAt: number
  totalRecords: number
  imageCount: number
  historyCount: number
}

export interface CloudProfileSummary {
  nickname: string
  isDefault: boolean
  exportedAt: number
  totalRecords: number
  updatedAt: number
}

export interface CloudPushResult {
  exportedAt: number
  counts: ExportCounts
  uploadedImages: number
  skippedImages: number
}

export interface CloudPullResult {
  stats: BackupStats
  downloadedImages: number
}

export interface CloudSyncOptions {
  token: string
  /** 用户称呼（留空走默认空间；填「小明」「妈妈」等则按称呼在云端隔离备份）。 */
  profile?: string
  baseUrl?: string
  includeApiKey?: boolean
  now?: number
  onProgress?: (text: string) => void
  fetcher?: SyncFetcher
}

const IMAGE_CONCURRENCY = 3

export function normalizeCloudProfile(raw: string | null | undefined): string {
  return (raw ?? '').trim().replace(/\s+/g, ' ').slice(0, 24)
}

function apiUrl(baseUrl: string | undefined, path: string, profile?: string): string {
  const base = (baseUrl ?? '').trim().replace(/\/+$/, '')
  const p = normalizeCloudProfile(profile)
  if (p === '') return `${base}${path}`
  const sep = path.includes('?') ? '&' : '?'
  return `${base}${path}${sep}profile=${encodeURIComponent(p)}`
}

function authHeaders(token: string, extra?: Record<string, string>): Record<string, string> {
  return {
    Authorization: `Bearer ${token.trim()}`,
    ...(extra ?? {}),
  }
}

async function readErrorText(res: Response): Promise<string> {
  try {
    const text = await res.text()
    if (!text) return `HTTP ${res.status}`
    try {
      const parsed = JSON.parse(text) as { error?: unknown }
      if (typeof parsed?.error === 'string' && parsed.error.trim() !== '') return parsed.error.trim()
    } catch {
      // ignore
    }
    return text.slice(0, 160)
  } catch {
    return `HTTP ${res.status}`
  }
}

async function runPool<T>(items: readonly T[], concurrency: number, worker: (item: T, index: number) => Promise<void>): Promise<void> {
  if (items.length === 0) return
  let next = 0
  const workers = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    for (;;) {
      const idx = next
      next += 1
      if (idx >= items.length) return
      await worker(items[idx]!, idx)
    }
  })
  await Promise.all(workers)
}

function guessMime(name: string): string {
  const lower = name.toLowerCase()
  if (lower.endsWith('.png')) return 'image/png'
  if (lower.endsWith('.webp')) return 'image/webp'
  if (lower.endsWith('.gif')) return 'image/gif'
  return 'image/jpeg'
}

/** 列出云端已备份的用户空间列表（支持家人/多用户按称呼切换与恢复）。 */
export async function fetchCloudProfiles(
  options: Pick<CloudSyncOptions, 'token' | 'baseUrl' | 'fetcher'>,
): Promise<CloudProfileSummary[]> {
  const token = options.token.trim()
  if (token === '') throw new Error('请先输入云同步口令')
  const fetchFn: SyncFetcher = options.fetcher ?? ((u, i) => globalThis.fetch(u, i))
  const res = await fetchFn(apiUrl(options.baseUrl, '/api/sync/profiles'), {
    method: 'GET',
    headers: authHeaders(token),
  })
  if (!res.ok) throw new Error(await readErrorText(res))
  const body = (await res.json()) as { profiles?: unknown }
  if (!Array.isArray(body.profiles)) return []
  return body.profiles
    .filter((p): p is Record<string, unknown> => p !== null && typeof p === 'object')
    .map((p) => ({
      nickname: typeof p.nickname === 'string' ? p.nickname : '',
      isDefault: Boolean(p.isDefault),
      exportedAt: typeof p.exportedAt === 'number' ? p.exportedAt : 0,
      totalRecords: typeof p.totalRecords === 'number' ? p.totalRecords : 0,
      updatedAt: typeof p.updatedAt === 'number' ? p.updatedAt : 0,
    }))
}

/** 校验同步口令并读取指定用户空间的云端快照与图片元信息。 */
export async function fetchCloudStatus(
  options: Pick<CloudSyncOptions, 'token' | 'profile' | 'baseUrl' | 'fetcher'>,
): Promise<CloudSyncStatus> {
  const token = options.token.trim()
  if (token === '') throw new Error('请先输入云同步口令')
  const fetchFn: SyncFetcher = options.fetcher ?? ((u, i) => globalThis.fetch(u, i))
  const res = await fetchFn(apiUrl(options.baseUrl, '/api/sync/status', options.profile), {
    method: 'GET',
    headers: authHeaders(token),
  })
  if (!res.ok) throw new Error(await readErrorText(res))
  const body = (await res.json()) as Partial<CloudSyncStatus>
  return {
    profile: typeof body.profile === 'string' ? body.profile : normalizeCloudProfile(options.profile),
    hasSnapshot: Boolean(body.hasSnapshot),
    snapshotBytes: typeof body.snapshotBytes === 'number' ? body.snapshotBytes : 0,
    exportedAt: typeof body.exportedAt === 'number' ? body.exportedAt : 0,
    totalRecords: typeof body.totalRecords === 'number' ? body.totalRecords : 0,
    imageCount: typeof body.imageCount === 'number' ? body.imageCount : 0,
    historyCount: typeof body.historyCount === 'number' ? body.historyCount : 0,
  }
}

/**
 * 推送本地数据到私有 R2（按 profile 称呼分空间隔离存储）：
 * 1. 先检查云端缺失哪些照片，仅上传增量新照片；
 * 2. 再原子上传结构化快照（服务端自动保留最近 5 份历史快照并防空覆盖）。
 */
export async function pushCloudSync(
  db: AppDatabase,
  settings: SettingsStore,
  options: CloudSyncOptions,
): Promise<CloudPushResult> {
  const token = options.token.trim()
  if (token === '') throw new Error('请先输入云同步口令')
  const fetchFn: SyncFetcher = options.fetcher ?? ((u, i) => globalThis.fetch(u, i))
  const now = options.now ?? Date.now()
  const profile = options.profile
  options.onProgress?.('正在打包本地记录…')

  const data = await collectBackup(db, settings, {
    includeApiKey: options.includeApiKey ?? false,
    since: 0,
    now,
  })

  let uploadedImages = 0
  let skippedImages = 0

  if (data.images.length > 0) {
    options.onProgress?.(`正在比对 ${data.images.length} 张云端照片…`)
    const checkRes = await fetchFn(apiUrl(options.baseUrl, '/api/sync/images/check', profile), {
      method: 'POST',
      headers: authHeaders(token, { 'Content-Type': 'application/json' }),
      body: JSON.stringify({ names: data.images.map((i) => i.name) }),
    })
    if (!checkRes.ok) throw new Error(`照片比对失败：${await readErrorText(checkRes)}`)
    const checkBody = (await checkRes.json()) as { missing?: string[] }
    const missingSet = new Set(Array.isArray(checkBody.missing) ? checkBody.missing : [])
    const toUpload = data.images.filter((i) => missingSet.has(i.name))
    skippedImages = data.images.length - toUpload.length

    let done = 0
    await runPool(toUpload, IMAGE_CONCURRENCY, async (img) => {
      const res = await fetchFn(
        apiUrl(options.baseUrl, `/api/sync/images/${encodeURIComponent(img.name)}`, profile),
        {
          method: 'PUT',
          headers: authHeaders(token, { 'Content-Type': guessMime(img.name) }),
          body: img.file as BodyInit,
        },
      )
      if (!res.ok) throw new Error(`上传照片 ${img.name} 失败：${await readErrorText(res)}`)
      done += 1
      uploadedImages += 1
      options.onProgress?.(`正在上传新照片（${done}/${toUpload.length}）…`)
    })
  }

  options.onProgress?.('正在上传云端快照…')
  const snapRes = await fetchFn(apiUrl(options.baseUrl, '/api/sync/snapshot', profile), {
    method: 'PUT',
    headers: authHeaders(token, { 'Content-Type': 'application/json; charset=utf-8' }),
    body: data.rootJson,
  })
  if (!snapRes.ok) throw new Error(`上传快照失败：${await readErrorText(snapRes)}`)

  return {
    exportedAt: now,
    counts: data.counts,
    uploadedImages,
    skippedImages,
  }
}

function collectReferencedImageNames(rootJson: string): string[] {
  let parsed: unknown
  try {
    parsed = JSON.parse(rootJson)
  } catch {
    return []
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return []
  const obj = parsed as Record<string, unknown>
  const names = new Set<string>()
  const scanArr = (arr: unknown) => {
    if (!Array.isArray(arr)) return
    for (const item of arr) {
      if (!item || typeof item !== 'object' || Array.isArray(item)) continue
      for (const n of backupImageNames(item as Record<string, unknown>)) {
        if (n.trim() !== '') names.add(n.trim())
      }
    }
  }
  scanArr(obj.history)
  scanArr(obj.meals)
  return [...names]
}

/**
 * 从私有 R2 拉取指定用户空间的云端快照与照片，按内容键追加去重恢复到本地 IndexedDB，并强制 flush 落盘。
 */
export async function pullCloudSync(
  db: AppDatabase,
  settings: SettingsStore,
  options: CloudSyncOptions,
): Promise<CloudPullResult> {
  const token = options.token.trim()
  if (token === '') throw new Error('请先输入云同步口令')
  const fetchFn: SyncFetcher = options.fetcher ?? ((u, i) => globalThis.fetch(u, i))
  const now = options.now ?? Date.now()
  const profile = options.profile
  options.onProgress?.('正在下载云端快照…')

  const snapRes = await fetchFn(apiUrl(options.baseUrl, '/api/sync/snapshot', profile), {
    method: 'GET',
    headers: authHeaders(token),
  })
  if (!snapRes.ok) throw new Error(`拉取快照失败：${await readErrorText(snapRes)}`)
  const rootJson = await snapRes.text()

  const imageNames = collectReferencedImageNames(rootJson)
  const images = new Map<string, Uint8Array>()
  let downloadedImages = 0
  let expandedBytes = new TextEncoder().encode(rootJson).byteLength

  if (imageNames.length > 0) {
    let done = 0
    await runPool(imageNames, IMAGE_CONCURRENCY, async (name) => {
      const res = await fetchFn(
        apiUrl(options.baseUrl, `/api/sync/images/${encodeURIComponent(name)}`, profile),
        {
          method: 'GET',
          headers: authHeaders(token),
        },
      )
      done += 1
      if (res.ok) {
        const bytes = new Uint8Array(await res.arrayBuffer())
        if (bytes.byteLength > 0) {
          images.set(name, bytes)
          expandedBytes += bytes.byteLength
          downloadedImages += 1
        }
      }
      options.onProgress?.(`正在下载云端照片（${done}/${imageNames.length}）…`)
    })
  }

  options.onProgress?.('正在写入本地数据库…')
  const stats = await importArchive(db, settings, { rootJson, images, expandedBytes }, now)
  await db.flush()
  return { stats, downloadedImages }
}
