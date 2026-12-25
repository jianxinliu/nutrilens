import 'fake-indexeddb/auto'
import { describe, expect, test } from 'vitest'
import { AppDatabase } from './AppDatabase'
import { MemorySettingsStorage, SettingsStore } from './SettingsStore'
import { fetchCloudStatus, pullCloudSync, pushCloudSync, type SyncFetcher } from './CloudSync'

function createMockWorkerFetcher(expectedToken: string): {
  fetcher: SyncFetcher
  store: Map<string, Uint8Array | string>
  putImageCalls: string[]
} {
  const store = new Map<string, Uint8Array | string>()
  const putImageCalls: string[] = []
  let exportedAt = 0
  let totalRecords = 0

  const fetcher: SyncFetcher = async (input, init) => {
    const url = new URL(input, 'https://meal.sdx88.com')
    const headers = new Headers(init?.headers)
    if (headers.get('authorization') !== `Bearer ${expectedToken}`) {
      return new Response(JSON.stringify({ error: '同步口令无效' }), { status: 401 })
    }
    const method = (init?.method ?? 'GET').toUpperCase()
    if (url.pathname === '/api/sync/status' && method === 'GET') {
      const imageCount = [...store.keys()].filter((k) => k.startsWith('images/')).length
      return new Response(
        JSON.stringify({
          ok: true,
          hasSnapshot: store.has('snapshots/latest.json'),
          snapshotBytes: String(store.get('snapshots/latest.json') ?? '').length,
          exportedAt,
          totalRecords,
          imageCount,
          historyCount: store.has('snapshots/latest.json') ? 1 : 0,
        }),
        { status: 200 },
      )
    }
    if (url.pathname === '/api/sync/images/check' && method === 'POST') {
      const body = JSON.parse(String(init?.body ?? '{}')) as { names: string[] }
      const missing = body.names.filter((n) => !store.has(`images/${n}`))
      return new Response(JSON.stringify({ missing, existingCount: body.names.length - missing.length }), { status: 200 })
    }
    if (url.pathname.startsWith('/api/sync/images/')) {
      const name = decodeURIComponent(url.pathname.slice('/api/sync/images/'.length))
      if (method === 'PUT') {
        const bytes = init?.body instanceof Uint8Array ? init.body : new Uint8Array(await new Response(init?.body).arrayBuffer())
        store.set(`images/${name}`, bytes)
        putImageCalls.push(name)
        return new Response(JSON.stringify({ ok: true }), { status: 200 })
      }
      if (method === 'GET') {
        const data = store.get(`images/${name}`)
        if (!(data instanceof Uint8Array)) return new Response('not found', { status: 404 })
        return new Response(data as BodyInit, { status: 200 })
      }
    }
    if (url.pathname === '/api/sync/snapshot') {
      if (method === 'PUT') {
        const text = String(init?.body ?? '')
        const parsed = JSON.parse(text) as { exportedAt?: number; history?: unknown[] }
        exportedAt = parsed.exportedAt ?? Date.now()
        totalRecords = Array.isArray(parsed.history) ? parsed.history.length : 0
        store.set('snapshots/latest.json', text)
        return new Response(JSON.stringify({ ok: true }), { status: 200 })
      }
      if (method === 'GET') {
        const text = store.get('snapshots/latest.json')
        if (typeof text !== 'string') return new Response('not found', { status: 404 })
        return new Response(text, { status: 200 })
      }
    }
    return new Response('not found', { status: 404 })
  }

  return { fetcher, store, putImageCalls }
}

describe('CloudSync', () => {
  test('推送增量去重图片并能完整拉取恢复到全新本地库', async () => {
    const mock = createMockWorkerFetcher('secret-token-123')
    const db1 = await AppDatabase.open({ databaseName: `cloud-src-${Date.now()}-${Math.random()}` })
    const settings1 = new SettingsStore(new MemorySettingsStorage())

    const imgPath = await db1.images.saveForHistory(new Uint8Array([1, 2, 3, 4]))
    db1.history.insert({
      createdAt: 10_000,
      title: '纯牛奶',
      rawText: '能量 280kJ',
      verdictLevel: 'good',
      verdictTitle: '比较均衡',
      verdictSummary: '低糖低钠',
      energyKJ: 280,
      sodiumMg: 50,
      sugarG: 4.5,
      imagePath: imgPath,
      kind: 'nutrition',
      subtitle: '',
      isSample: false,
      source: 'ai_vision',
    })
    await db1.flush()

    // 首次推送：上传 1 张图片 + 快照
    const firstPush = await pushCloudSync(db1, settings1, {
      token: 'secret-token-123',
      now: 20_000,
      fetcher: mock.fetcher,
    })
    expect(firstPush.uploadedImages).toBe(1)
    expect(firstPush.skippedImages).toBe(0)

    // 二次推送：图片已存在，0 张重复上传
    const secondPush = await pushCloudSync(db1, settings1, {
      token: 'secret-token-123',
      now: 30_000,
      fetcher: mock.fetcher,
    })
    expect(secondPush.uploadedImages).toBe(0)
    expect(secondPush.skippedImages).toBe(1)
    expect(mock.putImageCalls).toHaveLength(1)

    const status = await fetchCloudStatus({ token: 'secret-token-123', fetcher: mock.fetcher })
    expect(status.hasSnapshot).toBe(true)
    expect(status.imageCount).toBe(1)

    // 换一台新设备（空库）从云端拉取恢复
    const db2 = await AppDatabase.open({ databaseName: `cloud-dst-${Date.now()}-${Math.random()}` })
    const settings2 = new SettingsStore(new MemorySettingsStorage())
    const pulled = await pullCloudSync(db2, settings2, {
      token: 'secret-token-123',
      now: 40_000,
      fetcher: mock.fetcher,
    })
    expect(pulled.stats.history).toBe(1)
    expect(pulled.downloadedImages).toBe(1)
    expect(db2.history.all()[0]?.title).toBe('纯牛奶')

    await db1.close()
    await db2.close()
  })

  test('口令错误时返回明确错误', async () => {
    const mock = createMockWorkerFetcher('secret-token-123')
    await expect(fetchCloudStatus({ token: 'wrong-token', fetcher: mock.fetcher })).rejects.toThrow('同步口令无效')
  })

  test('按用户称呼传递 profile 查询参数并能列出云端多用户空间', async () => {
    const seenUrls: string[] = []
    const fetcher: SyncFetcher = async (input) => {
      seenUrls.push(input)
      const url = new URL(input, 'https://meal.sdx88.com')
      if (url.pathname === '/api/sync/profiles') {
        return new Response(
          JSON.stringify({
            ok: true,
            profiles: [
              { nickname: '小明', isDefault: false, exportedAt: 20_000, totalRecords: 12, updatedAt: 20_000 },
              { nickname: '', isDefault: true, exportedAt: 10_000, totalRecords: 5, updatedAt: 10_000 },
            ],
          }),
          { status: 200 },
        )
      }
      return new Response(
        JSON.stringify({
          ok: true,
          profile: url.searchParams.get('profile') ?? '',
          hasSnapshot: true,
          snapshotBytes: 120,
          exportedAt: 20_000,
          totalRecords: 12,
          imageCount: 4,
          historyCount: 1,
        }),
        { status: 200 },
      )
    }

    const { fetchCloudProfiles } = await import('./CloudSync')
    const st = await fetchCloudStatus({ token: 'tok', profile: '  小明  ', fetcher })
    expect(st.hasSnapshot).toBe(true)
    expect(seenUrls[0]).toContain('profile=%E5%B0%8F%E6%98%8E')

    const profiles = await fetchCloudProfiles({ token: 'tok', fetcher })
    expect(profiles).toHaveLength(2)
    expect(profiles[0]?.nickname).toBe('小明')
    expect(profiles[1]?.isDefault).toBe(true)
  })
})
