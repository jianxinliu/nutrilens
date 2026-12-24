import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { makeAiSettings } from './AiSettings'
import { AppDatabase } from './AppDatabase'
import {
  BackupDedupe,
  backupFileName,
  backupImageNames,
  exportBackup,
  collectBackup,
  importBackup,
  isSampleFlag,
  mergeReviews,
  packBackup,
  purgeDuplicateRecords,
  readArchive,
  writeZip
} from './index'
import { MemorySettingsStorage, SettingsStore } from './SettingsStore'

let seq = 0
const names: string[] = []
const dbs: AppDatabase[] = []

function uniqueName(): string {
  const n = `nutrilens-backup-test-${Date.now()}-${seq++}`
  names.push(n)
  return n
}

async function openDb(): Promise<AppDatabase> {
  const db = await AppDatabase.open({ databaseName: uniqueName() })
  dbs.push(db)
  return db
}

function newSettings(): SettingsStore {
  return new SettingsStore(new MemorySettingsStorage())
}

afterEach(async () => {
  for (const db of dbs.splice(0)) await db.close().catch(() => undefined)
  for (const name of names.splice(0)) await AppDatabase.destroy(name)
})

async function seed(db: AppDatabase, settings: SettingsStore): Promise<void> {
  const histImage = (await db.images.saveForHistory(new Blob(['hist-img'], { type: 'image/jpeg' }))) as string
  db.history.insert({
    createdAt: 1000,
    title: '燕麦片',
    rawText: '营养成分表 raw',
    verdictLevel: 'good',
    verdictTitle: '比较均衡',
    verdictSummary: '适合早餐',
    energyKJ: 1600,
    sodiumMg: 10,
    sugarG: 2,
    imagePath: histImage,
    kind: 'nutrition',
    subtitle: '每 100g',
    isSample: false,
    source: 'photo'
  })

  const mealImage = (await db.images.saveForMeal(new Blob(['meal-img'], { type: 'image/png' }))) as string
  db.meal.insert({
    eatenAt: 2000,
    mealType: '早餐',
    imagePath: mealImage,
    itemsJson: '{"items":[{"name":"燕麦片"}]}',
    kcalMid: 300,
    proteinG: 10,
    fatG: 5,
    carbG: 40,
    fiberG: 6,
    sodiumMg: 100,
    source: 'photo',
    createdAt: 2100,
    updatedAt: 2200
  })

  db.memory.insert({
    category: 'diet',
    content: '不吃辣',
    source: 'user',
    firstSeenAt: 3000,
    lastSeenAt: 4000,
    mentions: 2,
    status: 'active'
  })
  db.consultSession.insert({ title: '咨询', messagesJson: '[{"role":"user"}]', createdAt: 5000, updatedAt: 6000 })
  db.water.insert({ at: 7000, ml: 250 })
  db.aiUsage.insert({
    createdAt: 8000,
    purpose: 'chat',
    provider: 'deepseek',
    model: 'deepseek-flash',
    requests: 1,
    promptTokens: 10,
    cacheHitTokens: 2,
    cacheMissTokens: 8,
    completionTokens: 5,
    reasoningTokens: 0,
    searchCalls: 0,
    fetchCalls: 0,
    costYuan: 0.01,
    elapsedMs: 100,
    ok: true,
    note: ''
  })
  db.customStandard.insert({
    code: 'T/TEST',
    title: '测试标准',
    category: '其他',
    kind: '推荐',
    scope: '测试',
    keyPointsJson: '[]',
    createdAt: 9000
  })
  db.customGlycemic.insert({ id: 'oat', name: '燕麦', category: '谷物', gi: 55, source: 'AI', createdAt: 9500 })
  db.bodyMetric.insert({ kind: 'weight', value: 70, at: 10000, note: '晨起' })
  db.reviewStore.saveDay('2026-01-02', { signature: 'sig-day', createdAt: 11000, text: '今天吃得不错' })
  db.reviewStore.saveMeal(42, { signature: 'sig-meal', createdAt: 12000, text: '这条不计入备份' })

  settings.setAiSettings(
    makeAiSettings({
      provider: 'deepseek',
      baseUrl: 'https://api.deepseek.com/v1',
      apiKey: 'backup-test-key',
      model: 'deepseek-flash',
      temperature: 0.7,
      maxTokens: 2048,
      thinking: 'low',
      showThinking: true,
      answerStyle: 'neutral',
      webSearch: true,
      aiRecognition: true,
      customPrompt: '少盐',
      language: 'zh'
    })
  )
  settings.setThemeMode('dark')
  settings.setFontSize('large')
  settings.setVisualStyle('classic')
  settings.setSyncLauncherIcon(false)
  settings.setMemoryEnabled(true)
  settings.setWaterCupMl(300)
  settings.setDietSchoolId('dash')
  settings.setProfileIntroDone(true)
  settings.setMemoryConsentAsked(true)
  settings.setMemoryTidy(13000, '整理过了')
  settings.setLastBackupAt(14000)
  settings.setBackupPromptedAt(15000)
  settings.setLastWeekReportShownAt(16000)
}

describe('Backup 完整导出与导入', () => {
  it('导出 JSON 结构与 Android 对齐，包含全部表、设置与图片', async () => {
    const db = await openDb()
    const settings = newSettings()
    await seed(db, settings)

    const data = await collectBackup(db, settings, { now: 100000 })
    const root = JSON.parse(data.rootJson) as Record<string, unknown>
    expect(root.format).toBe('nutrilens-backup')
    expect(root.version).toBe(1)
    expect(root.exportedAt).toBe(100000)
    expect(root.incremental).toBe(false)
    expect(root.history).toHaveLength(1)
    expect(root.meals).toHaveLength(1)
    expect(root.consults).toHaveLength(1)
    expect(root.water).toHaveLength(1)
    expect(root.memories).toHaveLength(1)
    expect(root.usage).toHaveLength(1)
    expect(root.reviews).toHaveLength(1)
    expect(root.customStandards).toHaveLength(1)
    expect(root.customGi).toHaveLength(1)
    expect(root.bodyMetrics).toHaveLength(1)

    const h = (root.history as Record<string, unknown>[])[0]
    expect(h.image).toBeTruthy()
    expect(h.isSample).toBe(false)
    expect(h.createdAt).toBe(1000)

    const m = (root.meals as Record<string, unknown>[])[0]
    expect(m.mealType).toBe('早餐')
    expect(typeof m.itemsJson).toBe('string')
    expect(m.updatedAt).toBe(2200)
    expect(m.image).toBeTruthy()

    const st = root.settings as Record<string, unknown>
    expect(st.provider).toBe('deepseek')
    expect(st.apiKey).toBe('backup-test-key')
    expect(st.themeMode).toBe('dark')
    expect(st.waterCupMl).toBe(300)
    expect(st.lastBackupAt).toBe(14000)
    // 按天点评随备份导出，单餐点评不导出
    expect(root.reviews).toHaveLength(1)
    // 图片用 images/<basename> 条目
    expect(data.images.map((i) => i.name).sort()).toHaveLength(2)
    expect(data.images.every((i) => !i.name.includes('/'))).toBe(true)
    expect(data.counts).toEqual({
      history: 1,
      meals: 1,
      consults: 1,
      water: 1,
      memories: 1,
      usage: 1,
      customGi: 1,
      bodyMetrics: 1,
      customStandards: 1,
      reviews: 1
    })
  })

  it('导入新库：恢复所有表、设置、点评与图片 Blob（新路径）', async () => {
    const src = await openDb()
    const srcSettings = newSettings()
    await seed(src, srcSettings)
    const exported = await exportBackup(src, srcSettings, { now: 100000 })
    expect(exported.filename).toMatch(/^nutrilens-backup-\d{8}-\d{6}\.zip$/)
    expect(exported.blob.type).toBe('application/zip')

    const dst = await openDb()
    const dstSettings = newSettings()
    const stats = await importBackup(dst, dstSettings, exported.blob, 200000)

    expect(stats.history).toBe(1)
    expect(stats.meals).toBe(1)
    expect(stats.memories).toBe(1)
    expect(stats.consults).toBe(1)
    expect(stats.water).toBe(1)
    expect(stats.usage).toBe(1)
    expect(stats.customStandards).toBe(1)
    expect(stats.customGi).toBe(1)
    expect(stats.bodyMetrics).toBe(1)
    expect(stats.images).toBe(2)
    expect(stats.skippedHistory).toBe(0)

    const h = dst.history.all()[0]
    expect(h.title).toBe('燕麦片')
    expect(h.createdAt).toBe(1000)
    expect(h.isSample).toBe(false)
    expect(h.source).toBe('photo')
    expect(h.imagePath).toBeTruthy()
    expect(await dst.images.getDataUrl(h.imagePath as string)).toMatch(/^data:/)
    expect(await (await dst.images.getBlob(h.imagePath as string))?.text()).toBe('hist-img')

    const meal = dst.meal.all()[0]
    expect(meal.mealType).toBe('早餐')
    expect(meal.itemsJson).toBe('{"items":[{"name":"燕麦片"}]}')
    expect(meal.updatedAt).toBe(2200)
    expect(await (await dst.images.getBlob(meal.imagePath as string))?.text()).toBe('meal-img')

    expect(dst.memory.all()[0].content).toBe('不吃辣')
    expect(dst.consultSession.all()[0].title).toBe('咨询')
    expect(dst.water.all()[0].ml).toBe(250)
    expect(dst.aiUsage.observeAll()[0].purpose).toBe('chat')
    expect(dst.customStandard.all()[0].code).toBe('T/TEST')
    expect(dst.customGlycemic.all()[0].name).toBe('燕麦')
    expect(dst.bodyMetric.all()[0]).toMatchObject({ kind: 'weight', value: 70, note: '晨起' })

    expect(dst.reviewStore.loadDay('2026-01-02')?.text).toBe('今天吃得不错')
    expect(dst.reviewStore.loadDay('2026-01-02', 'sig-day')).not.toBeNull()
    expect(dst.reviewStore.loadDay('2026-01-02', 'other')).toBeNull()
    expect(dst.reviewStore.loadMeal(42)).toBeNull()

    const s = dstSettings.aiSettings()
    expect(s.provider).toBe('deepseek')
    expect(s.baseUrl).toBe('https://api.deepseek.com/v1')
    expect(s.apiKey).toBe('backup-test-key')
    expect(s.maxTokens).toBe(2048)
    expect(s.customPrompt).toBe('少盐')
    expect(dstSettings.themeMode()).toBe('dark')
    expect(dstSettings.fontSize()).toBe('large')
    expect(dstSettings.waterCupMl()).toBe(300)
    expect(dstSettings.dietSchoolId()).toBe('dash')
    expect(dstSettings.memoryEnabled()).toBe(true)
    expect(dstSettings.memoryLastTidyAt()).toBe(13000)
    expect(dstSettings.memoryTidySummary()).toBe('整理过了')
    expect(dstSettings.lastBackupAt()).toBe(14000)
    expect(dstSettings.backupPromptedAt()).toBe(15000)
    expect(dstSettings.lastWeekReportShownAt()).toBe(16000)
  })

  it('重复导入同一备份按内容键跳过，不新增记录与图片', async () => {
    const src = await openDb()
    const srcSettings = newSettings()
    await seed(src, srcSettings)
    const exported = await exportBackup(src, srcSettings, { now: 100000 })

    const dst = await openDb()
    const dstSettings = newSettings()
    await importBackup(dst, dstSettings, exported.blob)
    const second = await importBackup(dst, dstSettings, exported.blob)
    expect(second.history).toBe(0)
    expect(second.meals).toBe(0)
    expect(second.memories).toBe(0)
    expect(second.consults).toBe(0)
    expect(second.water).toBe(0)
    expect(second.images).toBe(0)
    expect(second.skippedHistory).toBe(1)
    expect(second.skippedMeals).toBe(1)
    expect(second.skippedMemories).toBe(1)
    expect(second.skippedConsults).toBe(1)
    expect(second.skippedWater).toBe(1)
    expect(dst.history.all()).toHaveLength(1)
    expect(dst.meal.all()).toHaveLength(1)
    expect(dst.memory.all()).toHaveLength(1)
    expect(await dst.images.listAllPaths()).toHaveLength(2)
  })

  it('不导出 API Key 时 JSON 不含 apiKey；导入保留本机 Key', async () => {
    const src = await openDb()
    const srcSettings = newSettings()
    await seed(src, srcSettings)
    const data = await collectBackup(src, srcSettings, { includeApiKey: false, now: 100000 })
    expect(data.rootJson).not.toContain('apiKey')
    expect(data.rootJson).not.toContain('backup-test-key')

    const dst = await openDb()
    const dstSettings = newSettings()
    dstSettings.setAiSettings(
      makeAiSettings({ provider: 'deepseek', baseUrl: 'https://api.deepseek.com/v1', apiKey: 'sk-local', model: 'other' })
    )
    const stats = await importBackup(dst, dstSettings, packBackup(data, 100000))
    expect(stats.history).toBe(1)
    expect(dstSettings.aiSettings().apiKey).toBe('sk-local')
    // 地址一致：provider/model 采用备份里的
    expect(dstSettings.aiSettings().model).toBe('deepseek-flash')
  })

  it('服务地址不同时不采用备份端点与 Key，也不把本机 Key 发给陌生地址', async () => {
    const src = await openDb()
    const srcSettings = newSettings()
    await seed(src, srcSettings)
    const exported = await exportBackup(src, srcSettings, { now: 100000 })

    const dst = await openDb()
    const dstSettings = newSettings()
    dstSettings.setAiSettings(
      makeAiSettings({ provider: 'openai', baseUrl: 'https://other.example/v1', apiKey: 'sk-local', model: 'local-model' })
    )
    await importBackup(dst, dstSettings, exported.blob)
    const s = dstSettings.aiSettings()
    expect(s.provider).toBe('openai')
    expect(s.baseUrl).toBe('https://other.example/v1')
    expect(s.model).toBe('local-model')
    expect(s.apiKey).toBe('sk-local')
    // 非端点设置照常导入
    expect(dstSettings.waterCupMl()).toBe(300)
    expect(dstSettings.themeMode()).toBe('dark')
  })

  it('本机尚未配置地址时采用备份端点；备份无 Key 时保留本机 Key', async () => {
    const src = await openDb()
    const srcSettings = newSettings()
    await seed(src, srcSettings)
    srcSettings.setAiSettings(
      makeAiSettings({ provider: 'deepseek', baseUrl: 'https://api.deepseek.com/v1', apiKey: '', model: 'deepseek-flash' })
    )
    const exported = await exportBackup(src, srcSettings, { now: 100000 })

    const dst = await openDb()
    const dstSettings = newSettings()
    dstSettings.setAiSettings(
      makeAiSettings({ provider: 'custom', baseUrl: '', apiKey: 'sk-local', model: 'm' })
    )
    await importBackup(dst, dstSettings, exported.blob)
    const s = dstSettings.aiSettings()
    expect(s.baseUrl).toBe('https://api.deepseek.com/v1')
    expect(s.provider).toBe('deepseek')
    expect(s.model).toBe('deepseek-flash')
    expect(s.apiKey).toBe('sk-local')
  })
})

describe('Backup 增量与限额校验', () => {
  it('增量只收集 since 之后变化的记录并生成增量文件名', async () => {
    const db = await openDb()
    const settings = newSettings()
    await seed(db, settings)

    db.history.insert({
      createdAt: 60000,
      title: '新增历史',
      rawText: 'raw2',
      verdictLevel: 'warn',
      verdictTitle: '注意',
      verdictSummary: '',
      energyKJ: 100,
      sodiumMg: 100,
      sugarG: 1,
      kind: 'nutrition'
    })
    db.water.insert({ at: 61000, ml: 200 })
    db.memory.insert({ category: 'goal', content: '减脂', source: 'user', firstSeenAt: 62000, lastSeenAt: 62000 })
    db.reviewStore.saveDay('2026-02-03', { signature: 's', createdAt: 63000, text: '新的点评' })
    db.reviewStore.saveDay('2026-01-02', { signature: 'sig-day', createdAt: 11000, text: '旧点评' })

    const since = 50000
    const data = await collectBackup(db, settings, { since, now: 70000 })
    expect(data.counts.history).toBe(1)
    expect(data.counts.meals).toBe(0)
    expect(data.counts.water).toBe(1)
    expect(data.counts.memories).toBe(1)
    const root = JSON.parse(data.rootJson) as Record<string, unknown>
    expect(root.incremental).toBe(true)
    expect(root.since).toBe(since)
    expect(root.reviews).toHaveLength(1)
    expect((root.reviews as Record<string, unknown>[])[0].dateKey).toBe('2026-02-03')

    const inc = await exportBackup(db, settings, { since, now: 70000 })
    expect(inc.filename).toMatch(/^nutrilens-增量-\d{8}-\d{6}\.zip$/)
    expect(backupFileName(0, 1)).toMatch(/^nutrilens-增量-/)
    expect(backupFileName(0, 0)).toMatch(/^nutrilens-backup-/)
  })

  it('缺少 backup.json 或根结构不是 JSON 对象时拒绝导入', async () => {
    const zip = writeZip([{ name: 'images/a.jpg', data: new TextEncoder().encode('x') }])
    await expect(readArchive(zip)).rejects.toThrow(/backup\.json/)
    const bad = writeZip([{ name: 'backup.json', data: new TextEncoder().encode('[]') }])
    const dst = await openDb()
    await expect(importBackup(dst, newSettings(), bad)).rejects.toThrow(/不是对象/)
  })

  it('导入后清理库内重复：保留 id 更小的一条并返回可删图片路径', async () => {
    const db = await openDb()
    const dupImage = (await db.images.saveForHistory(new Uint8Array([1]))) as string

    const base = {
      createdAt: 1000,
      title: '重复',
      rawText: 'same',
      verdictLevel: 'good',
      verdictTitle: '',
      verdictSummary: '',
      energyKJ: 0,
      sodiumMg: 0,
      sugarG: 0,
      kind: 'nutrition',
      subtitle: '',
      isSample: false,
      source: 'photo'
    }
    const h1 = db.history.insert(base)
    const h2 = db.history.insert({ ...base, imagePath: dupImage })
    const m1 = db.meal.insert({
      eatenAt: 2000,
      mealType: '午餐',
      itemsJson: '{"items":[{"name":"米饭"}]}',
      createdAt: 3000,
      updatedAt: 3000,
      source: 'photo'
    })
    const m2 = db.meal.insert({
      eatenAt: 2000,
      mealType: '午餐',
      itemsJson: '{"items":[{"name":"米饭"}]}',
      createdAt: 3000,
      updatedAt: 3000,
      imagePath: dupImage,
      source: 'photo'
    })
    const mem1 = db.memory.insert({ category: 'diet', content: ' 不吃辣 ', source: 'user', firstSeenAt: 1, lastSeenAt: 1 })
    const mem2 = db.memory.insert({ category: 'diet', content: '不吃辣', source: 'user', firstSeenAt: 2, lastSeenAt: 2 })
    db.consultSession.insert({ title: 't', messagesJson: '[]', createdAt: 1, updatedAt: 1 })
    db.consultSession.insert({ title: 't', messagesJson: '[]', createdAt: 1, updatedAt: 2 })
    db.water.insert({ at: 5, ml: 250 })
    db.water.insert({ at: 5, ml: 250 })

    const result = purgeDuplicateRecords(db)
    expect(result.historyRemoved).toBe(1)
    expect(result.mealsRemoved).toBe(1)
    expect(result.memoriesRemoved).toBe(1)
    expect(result.consultsRemoved).toBe(1)
    expect(result.waterRemoved).toBe(1)
    expect(result.totalRemoved).toBe(5)
    expect(result.imagePaths).toContain(dupImage)
    expect(db.history.all().map((h) => h.id)).toEqual([h1])
    expect(db.meal.all().map((m) => m.id)).toEqual([m1])
    expect(db.memory.all().map((m) => m.id)).toEqual([mem1])
    expect(mem2).toBeGreaterThan(mem1)
    expect(h2).toBeGreaterThan(h1)
    expect(m2).toBeGreaterThan(m1)
    expect(db.water.all()).toHaveLength(1)
    expect(db.consultSession.all()).toHaveLength(1)
  })
})

describe('Backup 小工具', () => {
  it('isSampleFlag 兼容布尔与数字；backupImageNames 合并去重', () => {
    expect(isSampleFlag(true)).toBe(true)
    expect(isSampleFlag(false)).toBe(false)
    expect(isSampleFlag(1)).toBe(true)
    expect(isSampleFlag(0)).toBe(false)
    expect(isSampleFlag('true')).toBe(false)
    expect(isSampleFlag(undefined)).toBe(false)

    expect(backupImageNames({ image: 'a.jpg', images: ['a.jpg', 'b.jpg', '', 3] })).toEqual(['a.jpg', 'b.jpg'])
    expect(backupImageNames({})).toEqual([])
  })

  it('mergeReviews 只接受安全日期键、非空文本且本地没有或更旧的点评', () => {
    const existing = {
      '2026-01-01': { signature: 'a', createdAt: 100, text: '本地' },
      '2026-01-02': { signature: 'b', createdAt: 300, text: '较新' }
    }
    const merged = mergeReviews(
      [
        { dateKey: '2026-01-01', signature: 'a', createdAt: 200, text: '备份较新' },
        { dateKey: '2026-01-02', signature: 'b', createdAt: 200, text: '旧' },
        { dateKey: '2026-01-03', signature: 'c', createdAt: 1, text: '新增' },
        { dateKey: '../../etc', signature: 'x', createdAt: 999, text: '危险' },
        { dateKey: '2026-01-04', signature: 'd', createdAt: 10, text: '   ' }
      ],
      existing
    )
    expect(merged.map((r) => r.dateKey)).toEqual(['2026-01-01', '2026-01-03'])
  })

  it('BackupDedupe 键与示例记录规则', () => {
    expect(BackupDedupe.historyKey(1, 'nutrition', 't', 'raw')).toBe(BackupDedupe.historyKey(1, 'nutrition', 't', 'raw'))
    expect(BackupDedupe.historyKey(1, 'nutrition', 't', 'raw')).not.toBe(BackupDedupe.historyKey(2, 'nutrition', 't', 'raw'))
    expect(BackupDedupe.memoryKey('diet', ' 不吃辣 ')).toBe(BackupDedupe.memoryKey('diet', '不吃辣'))
    expect(BackupDedupe.waterKey(5, 250)).toBe(BackupDedupe.waterKey(5, 250))
    expect(BackupDedupe.mealIdentityKeyOf({ createdAt: 1, eatenAt: 2, mealType: '午餐', itemsJson: '{"items":[{"name":"米饭"}]}' })).toContain('米饭')
    expect(BackupDedupe.firstFoodName('{"items":[]}')).toBe('')

    const sampleA = {
      id: 1,
      createdAt: 10,
      title: '每日坚果',
      rawText: 'raw',
      verdictLevel: 'good',
      verdictTitle: '',
      verdictSummary: '',
      energyKJ: 0,
      sodiumMg: 0,
      sugarG: 0,
      kind: 'nutrition',
      subtitle: '',
      isSample: true,
      source: 'photo',
      imagePath: null
    }
    expect(BackupDedupe.duplicateHistoryIds([sampleA, { ...sampleA, id: 2, createdAt: 99 }])).toEqual([2])
    expect(BackupDedupe.duplicateHistoryIds([{ ...sampleA, isSample: false }, { ...sampleA, id: 2, isSample: false }])).toEqual([2])
  })

  it('备份与恢复保留分钟级进食窗口（含 00:15）与自定义戒夜宵时间', async () => {
    const db1 = await openDb()
    const s1 = newSettings()
    s1.setEatingMethodId('tre_16_8')
    s1.setEatingWindowStartMinutes(15) // 00:15，验证不会被误判成 15 点
    s1.setEatingCutoffMinutes(19 * 60 + 30) // 19:30

    const exported = await exportBackup(db1, s1, { includeApiKey: false })
    const db2 = await openDb()
    const s2 = newSettings()
    await importBackup(db2, s2, exported.blob)

    expect(s2.eatingMethodId()).toBe('tre_16_8')
    expect(s2.eatingWindowStartMinutes()).toBe(15)
    expect(s2.eatingCutoffMinutes()).toBe(19 * 60 + 30)
  })
})
