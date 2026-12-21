/**
 * NutriLens 私有云同步 Worker（Cloudflare Workers Assets + R2）。
 *
 * - 非 `/api/*` 请求直接交给静态资源绑定 `ASSETS`（SPA 行为与原先完全一致）。
 * - `/api/sync/*` 全部需要 `Authorization: Bearer <SYNC_TOKEN>`（常量时间比对）。
 * - R2 存储布局：
 *   - `snapshots/latest.json`：最新全量结构化快照（与 backup.json 同格式）
 *   - `snapshots/history/<ts>.json`：自动保留最近 10 份历史快照，防误覆盖
 *   - `images/<safe-name>`：单张照片独立存储，按文件名去重，增量上传
 */

interface R2ObjectBodyLike {
  readonly size: number
  readonly etag: string
  readonly httpMetadata?: { contentType?: string }
  readonly customMetadata?: Record<string, string>
  text(): Promise<string>
  arrayBuffer(): Promise<ArrayBuffer>
  readonly body: ReadableStream | null
}

interface R2ListResultLike {
  objects: Array<{ key: string; size: number; uploaded: Date }>
  truncated: boolean
  cursor?: string
}

interface R2BucketLike {
  get(key: string): Promise<R2ObjectBodyLike | null>
  head(key: string): Promise<{ size: number; customMetadata?: Record<string, string> } | null>
  put(
    key: string,
    value: string | ArrayBuffer | Uint8Array | ReadableStream,
    options?: { httpMetadata?: { contentType?: string }; customMetadata?: Record<string, string> },
  ): Promise<unknown>
  delete(keys: string | string[]): Promise<void>
  list(options?: { prefix?: string; cursor?: string; limit?: number }): Promise<R2ListResultLike>
}

interface AssetsBindingLike {
  fetch(request: Request): Promise<Response>
}

export interface Env {
  ASSETS: AssetsBindingLike
  SYNC_BUCKET?: R2BucketLike
  SYNC_TOKEN?: string
}

const LATEST_SNAPSHOT_KEY = 'snapshots/latest.json'
const HISTORY_PREFIX = 'snapshots/history/'
const IMAGE_PREFIX = 'images/'
const MAX_HISTORY_SNAPSHOTS = 5
const IMAGE_GC_GRACE_MS = 24 * 3_600_000
const MAX_SNAPSHOT_BYTES = 20 * 1024 * 1024
const MAX_IMAGE_BYTES = 20 * 1024 * 1024
const SAFE_IMAGE_NAME = /^[0-9A-Za-z._-]{1,160}$/

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'content-type': 'application/json; charset=utf-8',
      'cache-control': 'no-store',
    },
  })
}

function timingSafeEqual(a: string, b: string): boolean {
  const enc = new TextEncoder()
  const ab = enc.encode(a)
  const bb = enc.encode(b)
  const len = Math.max(ab.length, bb.length)
  let diff = ab.length ^ bb.length
  for (let i = 0; i < len; i += 1) {
    diff |= (ab[i] ?? 0) ^ (bb[i] ?? 0)
  }
  return diff === 0
}

function checkAuth(request: Request, env: Env): Response | null {
  if (!env.SYNC_BUCKET) {
    return json({ error: '云端存储（R2）尚未绑定，请先在 Cloudflare 启用 R2 并部署' }, 503)
  }
  const expected = (env.SYNC_TOKEN ?? '').trim()
  if (expected.length < 8) {
    return json({ error: '服务端尚未配置 SYNC_TOKEN，请先运行 wrangler secret put SYNC_TOKEN' }, 503)
  }
  const auth = request.headers.get('authorization') ?? ''
  const token = auth.startsWith('Bearer ') ? auth.slice(7).trim() : ''
  if (token === '' || !timingSafeEqual(token, expected)) {
    return json({ error: '同步口令无效' }, 401)
  }
  return null
}

function isSafeImageName(name: string): boolean {
  return SAFE_IMAGE_NAME.test(name) && !name.includes('..') && !name.includes('/')
}

function summarizeSnapshot(raw: string): { exportedAt: number; totalRecords: number } | null {
  try {
    const parsed = JSON.parse(raw) as Record<string, unknown>
    if (!parsed || typeof parsed !== 'object' || parsed.format !== 'nutrilens-backup') return null
    const exportedAt = typeof parsed.exportedAt === 'number' ? parsed.exportedAt : 0
    const countOf = (key: string): number => (Array.isArray(parsed[key]) ? (parsed[key] as unknown[]).length : 0)
    const totalRecords =
      countOf('history') +
      countOf('meals') +
      countOf('consults') +
      countOf('water') +
      countOf('memories') +
      countOf('bodyMetrics')
    return { exportedAt, totalRecords }
  } catch {
    return null
  }
}

async function listAllObjects(
  bucket: R2BucketLike,
  prefix: string,
): Promise<Array<{ key: string; size: number; uploaded: Date }>> {
  const out: Array<{ key: string; size: number; uploaded: Date }> = []
  let cursor: string | undefined
  for (;;) {
    const page = await bucket.list({ prefix, cursor, limit: 1000 })
    for (const obj of page.objects) out.push(obj)
    if (!page.truncated || !page.cursor) break
    cursor = page.cursor
  }
  return out
}

async function listAllKeys(bucket: R2BucketLike, prefix: string): Promise<string[]> {
  return (await listAllObjects(bucket, prefix)).map((o) => o.key)
}

async function pruneOldHistory(bucket: R2BucketLike): Promise<number> {
  const keys = (await listAllKeys(bucket, HISTORY_PREFIX)).sort()
  if (keys.length <= MAX_HISTORY_SNAPSHOTS) return 0
  const stale = keys.slice(0, keys.length - MAX_HISTORY_SNAPSHOTS)
  await bucket.delete(stale)
  return stale.length
}

function extractReferencedImageNames(raw: string): Set<string> {
  const out = new Set<string>()
  try {
    const parsed = JSON.parse(raw) as Record<string, unknown>
    if (!parsed || typeof parsed !== 'object') return out
    const collect = (arr: unknown) => {
      if (!Array.isArray(arr)) return
      for (const item of arr) {
        if (!item || typeof item !== 'object') continue
        const rec = item as Record<string, unknown>
        if (typeof rec.image === 'string' && rec.image.trim() !== '') out.add(rec.image.trim())
        if (Array.isArray(rec.images)) {
          for (const n of rec.images) {
            if (typeof n === 'string' && n.trim() !== '') out.add(n.trim())
          }
        }
      }
    }
    collect(parsed.history)
    collect(parsed.meals)
  } catch {
    // ignore
  }
  return out
}

/** 清理已不在最新快照中引用、且上传超过宽限期的孤儿旧照片，避免云端存储无限增长。 */
async function pruneOrphanImages(bucket: R2BucketLike, latestRaw: string, now: number): Promise<number> {
  const active = extractReferencedImageNames(latestRaw)
  const objects = await listAllObjects(bucket, IMAGE_PREFIX)
  const stale: string[] = []
  for (const obj of objects) {
    const name = obj.key.slice(IMAGE_PREFIX.length)
    if (active.has(name)) continue
    const uploadedMs = obj.uploaded instanceof Date ? obj.uploaded.getTime() : 0
    if (uploadedMs > 0 && now - uploadedMs < IMAGE_GC_GRACE_MS) continue
    stale.push(obj.key)
  }
  if (stale.length === 0) return 0
  // R2 delete 单次最多 1000 个键
  for (let i = 0; i < stale.length; i += 1000) {
    await bucket.delete(stale.slice(i, i + 1000))
  }
  return stale.length
}

function historyTimestamp(ms: number): string {
  const d = new Date(ms)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getUTCFullYear()}${p(d.getUTCMonth() + 1)}${p(d.getUTCDate())}-${p(d.getUTCHours())}${p(d.getUTCMinutes())}${p(d.getUTCSeconds())}`
}

async function handleSync(request: Request, env: Env, url: URL): Promise<Response> {
  const denied = checkAuth(request, env)
  if (denied) return denied
  const bucket = env.SYNC_BUCKET!
  const path = url.pathname

  // 1. 状态与元信息
  if (path === '/api/sync/status' && request.method === 'GET') {
    const head = await bucket.head(LATEST_SNAPSHOT_KEY)
    const imageKeys = await listAllKeys(bucket, IMAGE_PREFIX)
    const historyKeys = await listAllKeys(bucket, HISTORY_PREFIX)
    const exportedAt = Number(head?.customMetadata?.exportedAt ?? '0') || 0
    const totalRecords = Number(head?.customMetadata?.totalRecords ?? '0') || 0
    return json({
      ok: true,
      hasSnapshot: head !== null,
      snapshotBytes: head?.size ?? 0,
      exportedAt,
      totalRecords,
      imageCount: imageKeys.length,
      historyCount: historyKeys.length,
    })
  }

  // 2. 下载最新快照
  if (path === '/api/sync/snapshot' && request.method === 'GET') {
    const obj = await bucket.get(LATEST_SNAPSHOT_KEY)
    if (!obj) return json({ error: '云端还没有备份快照' }, 404)
    const text = await obj.text()
    return new Response(text, {
      status: 200,
      headers: {
        'content-type': 'application/json; charset=utf-8',
        'cache-control': 'no-store',
      },
    })
  }

  // 3. 上传快照（含防空覆盖护栏 + 自动保留最近 10 份历史快照）
  if (path === '/api/sync/snapshot' && request.method === 'PUT') {
    const text = await request.text()
    const bytes = new TextEncoder().encode(text).byteLength
    if (bytes === 0 || bytes > MAX_SNAPSHOT_BYTES) {
      return json({ error: '快照大小超出限制（最大 20 MB）' }, 413)
    }
    const summary = summarizeSnapshot(text)
    if (!summary) return json({ error: '不是有效的 NutriLens 备份 JSON' }, 400)

    const force = url.searchParams.get('force') === '1'
    const existing = await bucket.head(LATEST_SNAPSHOT_KEY)
    const existingRecords = Number(existing?.customMetadata?.totalRecords ?? '0') || 0
    if (!force && existingRecords >= 3 && summary.totalRecords === 0) {
      return json(
        { error: `云端已有 ${existingRecords} 条记录，拒绝用空数据覆盖；如需恢复请点「从云端恢复」` },
        409,
      )
    }

    const now = Date.now()
    const meta = {
      exportedAt: String(summary.exportedAt || now),
      totalRecords: String(summary.totalRecords),
      savedAt: String(now),
    }
    await bucket.put(LATEST_SNAPSHOT_KEY, text, {
      httpMetadata: { contentType: 'application/json; charset=utf-8' },
      customMetadata: meta,
    })
    await bucket.put(`${HISTORY_PREFIX}${historyTimestamp(now)}-${now}.json`, text, {
      httpMetadata: { contentType: 'application/json; charset=utf-8' },
      customMetadata: meta,
    })
    const prunedSnapshots = await pruneOldHistory(bucket).catch(() => 0)
    const prunedImages = await pruneOrphanImages(bucket, text, now).catch(() => 0)
    return json({
      ok: true,
      exportedAt: summary.exportedAt || now,
      totalRecords: summary.totalRecords,
      prunedSnapshots,
      prunedImages,
    })
  }

  // 4. 批量检测云端缺失的图片名（增量上传关键）
  if (path === '/api/sync/images/check' && request.method === 'POST') {
    let body: { names?: unknown }
    try {
      body = (await request.json()) as { names?: unknown }
    } catch {
      return json({ error: '请求体格式错误' }, 400)
    }
    if (!Array.isArray(body.names)) return json({ error: '缺少 names 数组' }, 400)
    const wanted = body.names
      .filter((n): n is string => typeof n === 'string' && isSafeImageName(n))
      .slice(0, 5000)
    const existing = new Set((await listAllKeys(bucket, IMAGE_PREFIX)).map((k) => k.slice(IMAGE_PREFIX.length)))
    const missing = wanted.filter((name) => !existing.has(name))
    return json({ missing, existingCount: existing.size })
  }

  // 5. 单张图片上传 / 下载
  if (path.startsWith('/api/sync/images/')) {
    const rawName = decodeURIComponent(path.slice('/api/sync/images/'.length))
    if (!isSafeImageName(rawName)) return json({ error: '非法图片文件名' }, 400)
    const key = `${IMAGE_PREFIX}${rawName}`

    if (request.method === 'PUT') {
      const buf = await request.arrayBuffer()
      if (buf.byteLength === 0 || buf.byteLength > MAX_IMAGE_BYTES) {
        return json({ error: '图片大小超出限制（最大 20 MB）' }, 413)
      }
      const ct = request.headers.get('content-type') || 'image/jpeg'
      await bucket.put(key, buf, { httpMetadata: { contentType: ct } })
      return json({ ok: true, name: rawName, bytes: buf.byteLength })
    }

    if (request.method === 'GET') {
      const obj = await bucket.get(key)
      if (!obj) return json({ error: '图片不存在' }, 404)
      const buf = await obj.arrayBuffer()
      return new Response(buf, {
        status: 200,
        headers: {
          'content-type': obj.httpMetadata?.contentType || 'image/jpeg',
          'cache-control': 'private, max-age=31536000, immutable',
        },
      })
    }
  }

  return json({ error: 'Not Found' }, 404)
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url)
    if (url.pathname.startsWith('/api/sync/')) {
      return handleSync(request, env, url)
    }
    return env.ASSETS.fetch(request)
  },
}
