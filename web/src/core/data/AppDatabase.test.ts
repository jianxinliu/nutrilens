import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { AppDatabase } from './AppDatabase'
import type { HistoryEntity, MealEntity } from './Entities'

let seq = 0
const opened: AppDatabase[] = []
const names: string[] = []

async function open(now: () => number = () => 1_700_000_000_000): Promise<AppDatabase> {
  const name = `nutrilens-dao-test-${Date.now()}-${seq++}`
  names.push(name)
  const db = await AppDatabase.open({ databaseName: name, now })
  opened.push(db)
  return db
}

function historyInput(overrides: Partial<HistoryEntity> = {}) {
  return {
    createdAt: 1000,
    title: '每日坚果',
    rawText: 'raw',
    verdictLevel: 'good',
    verdictTitle: '比较均衡',
    verdictSummary: 'summary',
    energyKJ: 2000,
    sodiumMg: 100,
    sugarG: 5,
    ...overrides
  }
}

afterEach(async () => {
  for (const db of opened.splice(0)) {
    try {
      await db.close()
    } catch {
      // 已关闭
    }
  }
  for (const name of names.splice(0)) await AppDatabase.destroy(name)
})

describe('HistoryDao', () => {
  it('自增 id、按 createdAt 降序、默认值与更新/删除', async () => {
    const db = await open()
    const a = db.history.insert(historyInput({ createdAt: 1000, title: 'A' }))
    const b = db.history.insert(historyInput({ createdAt: 3000, title: 'B' }))
    const c = db.history.insert(historyInput({ createdAt: 2000, title: 'C', kind: 'ingredients', subtitle: '配料 3 项' }))
    expect([a, b, c]).toEqual([1, 2, 3])

    const all = db.history.all()
    expect(all.map((h) => h.title)).toEqual(['B', 'C', 'A'])
    expect(all[0].kind).toBe('nutrition')
    expect(all[0].isSample).toBe(false)
    expect(all[0].source).toBe('')
    expect(all[0].imagePath).toBeNull()
    expect(all.find((h) => h.id === c)?.subtitle).toBe('配料 3 项')

    db.history.updateRawText(b, 'new raw')
    expect(db.history.all().find((h) => h.id === b)?.rawText).toBe('new raw')
    db.history.deleteById(b)
    expect(db.history.all().map((h) => h.title)).toEqual(['C', 'A'])
    db.history.deleteById(999) // 不存在不抛
    db.history.clearAll()
    expect(db.history.all()).toEqual([])
  })

  it('allImagePaths 只返回非空路径，markSample 只标记标题与原文一致的记录', async () => {
    const db = await open()
    const id = db.history.insert(historyInput({ title: '示例', rawText: 'same', imagePath: 'scans/a.jpg' }))
    db.history.insert(historyInput({ title: '示例', rawText: 'other' }))
    db.history.insert(historyInput({ title: '普通', rawText: 'same', imagePath: 'scans/b.jpg' }))
    expect(db.history.allImagePaths()).toEqual(['scans/a.jpg', 'scans/b.jpg'])
    db.history.markSample('示例', 'same')
    expect(db.history.all().find((h) => h.id === id)?.isSample).toBe(true)
    expect(db.history.all().filter((h) => h.isSample)).toHaveLength(1)
  })
})

describe('AppDatabase 持久化', () => {
  it('flush 后重新 open 读到数据，自增序号接着往后', async () => {
    const name = `nutrilens-persist-${Date.now()}-${seq++}`
    names.push(name)
    const first = await AppDatabase.open({ databaseName: name, now: () => 5000 })
    first.history.insert(historyInput({ createdAt: 4000, title: '持久化' }))
    const mealId = first.meal.insert({
      eatenAt: 4000,
      mealType: 'lunch',
      itemsJson: '[]',
      source: 'photo',
      createdAt: 4000
    })
    first.water.insert({ at: 4500, ml: 250 })
    first.reviewStore.saveDay('2026-12-20', { text: '点评', signature: 'sig', createdAt: 4600 })
    await first.flush()
    await first.close()

    const second = await AppDatabase.open({ databaseName: name, now: () => 6000 })
    opened.push(second)
    expect(second.history.all()[0].title).toBe('持久化')
    const meal = second.meal.findById(mealId)
    expect(meal?.eatenAt).toBe(4000)
    expect(meal?.updatedAt).toBe(4000)
    expect(second.water.all()).toHaveLength(1)
    expect(second.reviewStore.loadDay('2026-12-20', 'sig')?.text).toBe('点评')
    // 新写入不能复用旧 id
    expect(second.history.insert(historyInput({ createdAt: 7000, title: '再来' }))).toBe(2)
    expect(second.meal.insert({ eatenAt: 8000, mealType: 'dinner', itemsJson: '[]', source: 'text', createdAt: 8000 })).toBe(2)
  })

  it('多次同步写只落一份一致快照；clearAll 也会持久化', async () => {
    const db = await open()
    for (let i = 0; i < 20; i++) db.water.insert({ at: 1000 + i, ml: 100 })
    await db.flush()
    expect(db.water.all()).toHaveLength(20)
    db.water.clearAll()
    await db.flush()
    expect(db.water.all()).toEqual([])
    expect(db.snapshotCopy().tables.water_log).toEqual([])
  })

  it('旧快照缺少列时回填默认值（meal.updatedAt = createdAt 等）', async () => {
    const name = `nutrilens-legacy-${Date.now()}-${seq++}`
    names.push(name)
    const raw = {
      version: 1,
      savedAt: 1,
      tables: {
        meal: [
          { id: 3, eatenAt: 100, mealType: 'lunch', imagePath: null, itemsJson: '[]', source: 'photo', createdAt: 100 }
        ],
        history: [
          {
            id: 2,
            createdAt: 100,
            title: '旧记录',
            rawText: '',
            verdictLevel: 'good',
            verdictTitle: '',
            verdictSummary: '',
            energyKJ: 0,
            sodiumMg: 0,
            sugarG: 0,
            imagePath: null,
            kind: 'nutrition',
            subtitle: ''
          }
        ]
      },
      sequences: {},
      reviews: {}
    }
    const { openDB } = await import('idb')
    const rawDb = await openDB(name, 1, {
      upgrade(d) {
        d.createObjectStore('snapshots')
        d.createObjectStore('images')
      }
    })
    await rawDb.put('snapshots', raw, 'main')
    rawDb.close()

    const db = await AppDatabase.open({ databaseName: name })
    opened.push(db)
    expect(db.meal.findById(3)?.updatedAt).toBe(100)
    expect(db.history.all()[0].isSample).toBe(false)
    expect(db.history.all()[0].source).toBe('')
    expect(db.history.insert(historyInput({ createdAt: 900 }))).toBe(3)
  })
})

describe('MealDao', () => {
  it('按 eatenAt 降序、范围查询、更新与删除', async () => {
    const db = await open()
    const m1 = db.meal.insert({ eatenAt: 500, mealType: 'breakfast', itemsJson: '[]', source: 'photo', createdAt: 500 })
    const m2 = db.meal.insert({ eatenAt: 200, mealType: 'lunch', itemsJson: '[{"name":"米饭"}]', source: 'text', createdAt: 200 })
    const m3 = db.meal.insert({ eatenAt: 900, mealType: 'dinner', itemsJson: '[]', source: 'text', createdAt: 900 })

    expect(db.meal.all().map((m) => m.id)).toEqual([m3, m1, m2])
    expect(db.meal.observeBetween(500, 900).map((m) => m.id)).toEqual([m1])
    expect(db.meal.findById(m2)?.itemsJson).toContain('米饭')
    expect(db.meal.findById(999)).toBeNull()

    const existing = db.meal.findById(m2) as MealEntity
    db.meal.update({ ...existing, kcalMid: 300, updatedAt: 2100 })
    expect(db.meal.findById(m2)?.kcalMid).toBe(300)
    expect(db.meal.findById(m2)?.updatedAt).toBe(2100)
    db.meal.deleteById(m1)
    expect(db.meal.all().map((m) => m.id)).toEqual([m3, m2])
    db.meal.clearAll()
    expect(db.meal.all()).toEqual([])
  })
})

describe('MemoryDao / ConsultSessionDao / WaterDao / AiUsageDao', () => {
  it('记忆活跃项按 lastSeenAt 降序，归档项不出现但 findSimilar 仍能找到', async () => {
    const db = await open()
    const id1 = db.memory.insert({ category: 'profile', content: '35 岁', source: 'chat', firstSeenAt: 1, lastSeenAt: 10 })
    const id2 = db.memory.insert({ category: 'health', content: '乳糖不耐受', source: 'user', firstSeenAt: 2, lastSeenAt: 20, mentions: 3 })
    expect(db.memory.allActive().map((m) => m.id)).toEqual([id2, id1])
    expect(db.memory.allActive()[0].mentions).toBe(3)
    db.memory.update({ ...(db.memory.findById(id2) as NonNullable<ReturnType<typeof db.memory.findById>>), status: 'archived' })
    expect(db.memory.allActive().map((m) => m.id)).toEqual([id1])
    expect(db.memory.findSimilar('health', '乳糖不耐受')?.id).toBe(id2)
  })

  it('咨询会话：置顶优先、按 updatedAt 降序；重命名与置顶', async () => {
    const db = await open()
    const a = db.consultSession.insert({ title: 'A', messagesJson: '[]', createdAt: 1, updatedAt: 10 })
    const b = db.consultSession.insert({ title: 'B', messagesJson: '[]', createdAt: 2, updatedAt: 20 })
    const c = db.consultSession.insert({ title: 'C', messagesJson: '[]', createdAt: 3, updatedAt: 5 })
    expect(db.consultSession.all().map((s) => s.title)).toEqual(['B', 'A', 'C'])
    db.consultSession.setPinned(c, true)
    expect(db.consultSession.all().map((s) => s.title)).toEqual(['C', 'B', 'A'])
    db.consultSession.rename(a, 'A2')
    expect(db.consultSession.findById(a)?.title).toBe('A2')
    db.consultSession.update({ ...(db.consultSession.findById(b) as NonNullable<ReturnType<typeof db.consultSession.findById>>), updatedAt: 30 })
    expect(db.consultSession.all()[0].title).toBe('C')
    expect(db.consultSession.all()[1].title).toBe('B')
    db.consultSession.deleteById(b)
    expect(db.consultSession.findById(b)).toBeNull()
    db.consultSession.clearAll()
    expect(db.consultSession.all()).toEqual([])
  })

  it('饮水 latest 与按时间范围；AI 用量按 createdAt 降序', async () => {
    const db = await open()
    db.water.insert({ at: 100, ml: 250 })
    db.water.insert({ at: 300, ml: 200 })
    db.water.insert({ at: 200, ml: 300 })
    expect(db.water.latest()?.at).toBe(300)
    expect(db.water.observeBetween(200, 300).map((w) => w.ml)).toEqual([300])
    expect(db.water.all().map((w) => w.at)).toEqual([300, 200, 100])
    db.water.deleteById(2)
    expect(db.water.all()).toHaveLength(2)

    db.aiUsage.insert({
      createdAt: 10,
      purpose: 'meal',
      provider: 'deepseek',
      model: 'deepseek-flash',
      requests: 1,
      promptTokens: 100,
      cacheHitTokens: 20,
      cacheMissTokens: 80,
      completionTokens: 30,
      reasoningTokens: 0,
      searchCalls: 0,
      fetchCalls: 0,
      costYuan: 0.01,
      elapsedMs: 120,
      ok: true,
      note: ''
    })
    db.aiUsage.insert({
      createdAt: 20,
      purpose: 'meal',
      provider: 'deepseek',
      model: 'deepseek-flash',
      requests: 1,
      promptTokens: 10,
      cacheHitTokens: 0,
      cacheMissTokens: 10,
      completionTokens: 5,
      reasoningTokens: 0,
      searchCalls: 0,
      fetchCalls: 0,
      costYuan: null,
      elapsedMs: 50,
      ok: false,
      note: 'fail'
    })
    expect(db.aiUsage.observeAll().map((u) => u.createdAt)).toEqual([20, 10])
    expect(db.aiUsage.observeAll()[1].costYuan).toBe(0.01)
    db.aiUsage.clearAll()
    expect(db.aiUsage.observeAll()).toEqual([])
  })
})

describe('自定义表与身体指标', () => {
  it('custom_food 同 id 覆盖、按 normalizedName 查找', async () => {
    const db = await open()
    const food = {
      id: 'quinoa',
      normalizedName: 'quinoa',
      name: '藜麦',
      aliasesJson: '["quinoa"]',
      category: '谷薯类',
      baseGrams: 100,
      kcal: 120,
      proteinG: 4.4,
      fatG: 1.9,
      carbsG: 21.3,
      fiberG: 2.8,
      sodiumMg: 7,
      createdAt: 1
    }
    db.customFood.insert(food)
    db.customFood.insert({ ...food, kcal: 130, createdAt: 2 })
    expect(db.customFood.all()).toHaveLength(1)
    expect(db.customFood.findByNormalizedName('quinoa')?.kcal).toBe(130)
    expect(db.customFood.all()[0].source).toBe('ai')
    db.customFood.deleteById('quinoa')
    expect(db.customFood.all()).toHaveLength(0)
  })

  it('custom_standard 按 code 覆盖；custom_gi 按 id 覆盖；均按 createdAt 降序', async () => {
    const db = await open()
    db.customStandard.insert({ code: 'GB/T 19266', title: '五常大米', category: '粮食', scope: '', keyPointsJson: '[]', createdAt: 1 })
    db.customStandard.insert({ code: 'GB/T 19266', title: '五常大米（更新）', category: '粮食', scope: '', keyPointsJson: '[]', createdAt: 2 })
    db.customStandard.insert({ code: 'GB 1234', title: '标准二', category: '粮食', scope: '', keyPointsJson: '[]', createdAt: 3 })
    expect(db.customStandard.all()).toHaveLength(2)
    expect(db.customStandard.findByCode('GB/T 19266')?.title).toBe('五常大米（更新）')
    expect(db.customStandard.all()[0].code).toBe('GB 1234')
    expect(db.customStandard.all()[0].year).toBe('')
    expect(db.customStandard.all()[0].relatedJson).toBe('[]')
    db.customStandard.deleteByCode('GB 1234')
    expect(db.customStandard.all()).toHaveLength(1)

    db.customGlycemic.insert({ id: '藜麦', name: '藜麦', category: '谷薯类', gi: 53, createdAt: 1 })
    db.customGlycemic.insert({ id: '藜麦', name: '藜麦', category: '谷薯类', gi: 55, createdAt: 2 })
    db.customGlycemic.insert({ id: '荞麦', name: '荞麦', category: '谷薯类', gi: 54, createdAt: 3 })
    expect(db.customGlycemic.all()).toHaveLength(2)
    expect(db.customGlycemic.all()[0].id).toBe('荞麦')
    expect(db.customGlycemic.all().find((g) => g.id === '藜麦')?.gi).toBe(55)
    db.customGlycemic.deleteById('荞麦')
    expect(db.customGlycemic.all()).toHaveLength(1)
  })

  it('body_metric 按 at 降序，second 仅血压有；删除与清空', async () => {
    const db = await open()
    const a = db.bodyMetric.insert({ kind: 'weight', value: 70, at: 100 })
    const b = db.bodyMetric.insert({ kind: 'bp', value: 120, second: 80, at: 200, note: '晨起' })
    expect(db.bodyMetric.all().map((x) => x.id)).toEqual([b, a])
    expect(db.bodyMetric.all()[0].second).toBe(80)
    expect(db.bodyMetric.all()[1].second).toBeNull()
    expect(db.bodyMetric.all()[1].note).toBe('')
    db.bodyMetric.deleteById(b)
    expect(db.bodyMetric.all().map((x) => x.id)).toEqual([a])
    db.bodyMetric.clearAll()
    expect(db.bodyMetric.all()).toEqual([])
  })
})

describe('MealReviewStore 与快照联动', () => {
  it('按餐/按天点评保存、按签名匹配、删除与 clear', async () => {
    const db = await open()
    const store = db.reviewStore
    store.saveMeal(1, { text: '不错', signature: 'sig1', createdAt: 100 })
    store.saveDay('2026-12-20', { text: '今日均衡', signature: 'sig2', createdAt: 200 })
    expect(store.loadMeal(1)?.text).toBe('不错')
    expect(store.loadMeal(1, 'sig1')?.text).toBe('不错')
    expect(store.loadMeal(1, 'other')).toBeNull()
    expect(store.loadDay('2026-12-20')?.text).toBe('今日均衡')
    expect(store.allDays()['2026-12-20'].signature).toBe('sig2')
    store.deleteMeal(1)
    expect(store.loadMeal(1)).toBeNull()
    store.deleteDay('2026-12-20')
    expect(store.allDays()).toEqual({})
    store.saveDay('2026-12-21', { text: 'x', signature: 's', createdAt: 1 })
    store.clear()
    expect(store.allDays()).toEqual({})
  })
})
