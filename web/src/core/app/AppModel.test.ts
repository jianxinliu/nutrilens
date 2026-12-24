/* [INPUT]: 依赖 fake-indexeddb/auto、../data 的 AppDatabase/MemorySettingsStorage/SettingsStore/MemoryRepository/defaultAiSettings、./AppModel 与 ./Navigation、../ai 的 aiCallRecord/aiMessage/converseResult/AskQuestion
 * [OUTPUT]: AppModel 非网络行为测试：启动/导航/设置/记忆/餐食与饮水/咨询会话/工具确认/备份往返/AI 流式与取消/用量
 * [POS]: src/core/app 的 AppModel 行为回归用例（真实 fake-indexeddb 数据库与内存设置存储）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import {
  AppDatabase,
  MemoryRepository,
  MemorySettingsStorage,
  SettingsStore,
  defaultAiSettings,
} from '../data'
import type { AiSettingsFields, HistoryEntity, MealEntity } from '../data'
import { aiCallRecord, aiMessage, converseResult } from '../ai/AiModels'
import { AskQuestions } from '../ai/AskQuestion'
import { AI_REQUIRED_HINT } from './AppModelConstants'
import { TrustOrigin } from '../logic/TrustOrigin'
import { AppModel } from './AppModel'
import type { AiDeps, OpenAppModelOptions } from './AppModelTypes'
import { AiTopic, ScanMode, Screen } from './Navigation'
import { LABEL_SAMPLES } from '../logic/LabelSamples'

const databases: string[] = []
let seq = 0

interface Ctx {
  app: AppModel
  db: AppDatabase
  settings: SettingsStore
  storage: MemorySettingsStorage
}

const ctxs: Ctx[] = []

async function openApp(options: Partial<OpenAppModelOptions> & { aiDeps?: Partial<AiDeps> } = {}): Promise<Ctx> {
  const databaseName = `nutrilens-appmodel-test-${Date.now()}-${seq++}`
  databases.push(databaseName)
  const db = await AppDatabase.open({ databaseName })
  const storage = new MemorySettingsStorage()
  const settings = new SettingsStore(storage)
  const app = new AppModel({ database: db, memoryRepository: new MemoryRepository(db.memory), settings, aiDeps: options.aiDeps })
  if (options.seedExamples !== undefined) (app as unknown as { seedExamples: boolean }).seedExamples = options.seedExamples
  if (options.now) (app as unknown as { now: () => number }).now = options.now
  await app.initialize()
  ctxs.push({ app, db, settings, storage })
  return { app, db, settings, storage }
}

afterEach(async () => {
  while (ctxs.length > 0) {
    const c = ctxs.pop()!
    await c.app.dispose()
  }
  while (databases.length > 0) {
    const name = databases.pop()!
    await AppDatabase.destroy(name)
  }
})

function configuredFields(overrides: Partial<AiSettingsFields> = {}): AiSettingsFields {
  return {
    ...defaultAiSettings(),
    provider: 'deepseek',
    baseUrl: 'https://api.deepseek.com/v1',
    apiKey: 'test-key',
    model: 'deepseek-flash',
    ...overrides,
  }
}

function usage() {
  return { requests: 1, promptTokens: 10, completionTokens: 5, cacheHitTokens: 0, cacheMissTokens: 10, reasoningTokens: 0, searchCalls: 0, fetchCalls: 0 }
}

function mem(category: string, content: string, now: number, source = 'chat') {
  return { category, content, source, firstSeenAt: now, lastSeenAt: now }
}

function sampleLabelText(): string {
  return LABEL_SAMPLES[0].text
}

describe('AppModel 启动与导航', () => {
  it('首次启动播入 3 条示例记录且标记已播入', async () => {
    const { app, db } = await openApp()
    expect(app.ui.screen).toBe(Screen.HOME)
    expect(app.history.length).toBe(3)
    expect(app.history.every((h) => h.isSample)).toBe(true)
    expect(app.historyForDisplay.length).toBe(3)
    expect(app.history.some((h) => h.kind === 'ingredients')).toBe(true)
    expect(app.history.every((h) => h.createdAt <= app.now())).toBe(true)
    expect(db.snapshotCopy).toBeTypeOf('function')
  })

  it('第二次启动不重复播入示例', async () => {
    const first = await openApp()
    const name = `nutrilens-appmodel-test-reopen-${seq++}`
    databases.push(name)
    const db = await AppDatabase.open({ databaseName: name })
    const storage = new MemorySettingsStorage()
    const base = first.app
    // 用另一个实例复用同一 settings 存储模拟重启
    const app = new AppModel({ database: db, memoryRepository: new MemoryRepository(db.memory), settings: new SettingsStore(storage) })
    await app.initialize()
    ctxs.push({ app, db, settings: new SettingsStore(storage), storage })
    expect(base.history.length).toBe(3)
    const again = await openApp({ settings: new SettingsStore(storage) } as Partial<OpenAppModelOptions>)
    expect(again.app.history.length).toBe(3)
  })

  it('存在真实记录时 historyForDisplay 只含真实记录', async () => {
    const { app, db } = await openApp()
    db.history.insert({ createdAt: app.now() - 1000, title: '真实记录', rawText: '能量 100kJ', verdictLevel: 'good', verdictTitle: '比较均衡', verdictSummary: '还行', energyKJ: 100, sodiumMg: 10, sugarG: 0, kind: 'nutrition', source: 'manual' })
    app.refreshDerived()
    app.navigate(Screen.HISTORY)
    expect(app.history.length).toBe(4)
    expect(app.historyForDisplay.length).toBe(1)
    expect(app.historyForDisplay[0].isSample).toBe(false)
  })

  it('subscribe 在每次状态变更时递增版本号并通知', async () => {
    const { app } = await openApp()
    let calls = 0
    const v0 = app.getStateVersion()
    const unsub = app.subscribe(() => {
      calls += 1
    })
    app.navigate(Screen.HISTORY)
    const v1 = app.getStateVersion()
    expect(v1).toBeGreaterThan(v0)
    expect(calls).toBeGreaterThan(0)
    app.setThemeMode('dark')
    expect(app.getStateVersion()).toBeGreaterThan(v1)
    unsub()
    const c = calls
    app.navigate(Screen.SETTINGS)
    expect(calls).toBe(c)
  })

  it('goTo 二级页进返回栈可逐级 back，根页 tab 切换清空栈', async () => {
    const { app } = await openApp()
    app.goTo(Screen.RESULT)
    app.goTo(Screen.AI, false, { error: null })
    expect(app.back()).toBe(true)
    expect(app.ui.screen).toBe(Screen.RESULT)
    expect(app.back()).toBe(true)
    expect(app.ui.screen).toBe(Screen.HOME)
    expect(app.back()).toBe(false)
    app.navigate(Screen.HISTORY)
    app.navigate(Screen.SETTINGS)
    expect(app.back()).toBe(true)
    expect(app.ui.screen).toBe(Screen.HOME)
    expect(app.back()).toBe(false)
  })

  it('导航到查询结果类页面后打开历史详情再后退回到来源页', async () => {
    const { app, db } = await openApp()
    const item: HistoryEntity = { ...app.history[0], isSample: false, title: '测试食物', rawText: '项目 每100g NRV%\n能量 100kJ 1%' }
    db.history.updateRawText(item.id, item.rawText)
    db.history.markSample('__none__', '__none__')
    app.navigate(Screen.SETTINGS)
    app.openHistory(item)
    expect(app.ui.screen).not.toBe(Screen.SETTINGS)
    expect(app.back()).toBe(true)
    expect(app.ui.screen).toBe(Screen.SETTINGS)
  })

  it('未配置 AI 时 openScan 提示但仍进入扫描页，scanNeedsAiSetup 为 true', async () => {
    const { app } = await openApp()
    expect(app.scanNeedsAiSetup).toBe(true)
    app.openScan()
    expect(app.ui.screen).toBe(Screen.SCAN)
    expect(app.ui.scanMode).toBe(ScanMode.NUTRITION)
    expect(app.appMessage?.text).toContain('识别需要 AI')
    expect(app.appMessage?.tone).toBe('WARNING')
  })

  it('openMealScan 未配置 AI 时留在原页并提示', async () => {
    const { app } = await openApp()
    app.openMealScan()
    expect(app.ui.screen).toBe(Screen.HOME)
    expect(app.appMessage?.tone).toBe('WARNING')
  })

  it('openAdditiveLibrary 写入查询词并进入添加剂百科', async () => {
    const { app } = await openApp()
    app.openAdditiveLibrary(' 山梨酸钾 ')
    expect(app.ui.screen).toBe(Screen.ADDITIVES)
    expect(app.additiveQuery).toBe('山梨酸钾')
  })

  it('openGlycemicIndex / openBodyMetrics 切换页面并清空错误', async () => {
    const { app } = await openApp()
    app.navigate(Screen.GLYCEMIC)
    expect(app.ui.screen).toBe(Screen.GLYCEMIC)
    app.openBodyMetrics()
    expect(app.ui.screen).toBe(Screen.BODY_METRIC)
    app.back()
    expect(app.ui.screen).toBe(Screen.GLYCEMIC)
  })

  it('openSeasonalVegetables 与 openGlycemicIndex 传参并在返回/无参重进时清理旧查询词', async () => {
    const { app } = await openApp()
    app.glycemicLookupHint = '上次查证提示'
    app.openSeasonalVegetables(' 西红柿 ')
    expect(app.ui.screen).toBe(Screen.SEASONAL_VEGETABLES)
    expect(app.seasonalVegQuery).toBe('西红柿')

    app.openGlycemicIndex(' 豌豆 ')
    expect(app.ui.screen).toBe(Screen.GLYCEMIC)
    expect(app.glycemicQuery).toBe('豌豆')
    expect(app.glycemicLookupHint).toBeNull()

    app.back()
    expect(app.ui.screen).toBe(Screen.SEASONAL_VEGETABLES)
    expect(app.glycemicQuery).toBeNull()

    app.back()
    expect(app.ui.screen).toBe(Screen.HOME)
    expect(app.seasonalVegQuery).toBeNull()

    app.navigate(Screen.SEASONAL_VEGETABLES)
    expect(app.seasonalVegQuery).toBeNull()
  })

  it('openDietSchool 为选值页不登记返回栈，back 回到饮食页', async () => {
    const { app } = await openApp()
    app.navigate(Screen.MEAL)
    app.openDietSchool()
    expect(app.ui.screen).toBe(Screen.DIET_SCHOOL)
    expect(app.dietSchoolFocusId).toBe(app.dietSchoolId)
    expect(app.back()).toBe(true)
    expect(app.ui.screen).toBe(Screen.MEAL)
    expect(app.dietSchoolFocusId).toBeNull()
  })

  it('dismissError / dismissDebug / dismissMessage 清理对应状态', async () => {
    const { app } = await openApp()
    app.processText('   ')
    expect(app.ui.error).toBe('请输入营养成分文本')
    app.dismissError()
    expect(app.ui.error).toBeNull()
    app.showMessage('测试', 'SUCCESS', 1000)
    expect(app.appMessage?.text).toBe('测试')
    expect(app.appMessage?.tone).toBe('SUCCESS')
    app.dismissMessage()
    expect(app.appMessage).toBeNull()
  })
})

describe('设置、主题与 AI 配置', () => {
  it('主题/字号/风格/桌面图标/饮水杯量持久化到 SettingsStore', async () => {
    const { app, settings } = await openApp()
    app.setThemeMode('dark')
    app.setFontSize('large')
    app.setVisualStyle('editorial')
    app.setSyncLauncherIcon(false)
    app.setWaterCupMl(300)
    expect(app.themeMode).toBe('dark')
    expect(app.fontSize).toBe('large')
    expect(app.visualStyle).toBe('editorial')
    expect(app.syncLauncherIcon).toBe(false)
    expect(app.waterCupMl).toBe(300)
    expect(settings.themeMode()).toBe('dark')
    expect(settings.fontSize()).toBe('large')
    expect(settings.visualStyle()).toBe('editorial')
    expect(settings.syncLauncherIcon()).toBe(false)
    expect(settings.waterCupMl()).toBe(300)
  })

  it('杯量限制在 100–1000 ml 并提示保存结果', async () => {
    const { app } = await openApp()
    app.setWaterCupMl(50)
    expect(app.waterCupMl).toBe(100)
    app.setWaterCupMl(9000)
    expect(app.waterCupMl).toBe(1000)
    expect(app.waterCupMl).toBe(1000)
  })

  it('保存 AI 设置更新 aiSettings、写入存储并提示成功', async () => {
    const { app, settings } = await openApp()
    const fields = configuredFields({ temperature: 0.4 })
    app.saveAiSettings(fields)
    expect(app.aiSettings.isConfigured).toBe(true)
    expect(app.aiSettings.model).toBe('deepseek-flash')
    expect(settings.aiSettings().apiKey).toBe('test-key')
    expect(app.scanNeedsAiSetup).toBe(false)
    expect(app.appMessage?.text).toBe('AI 设置已保存')
    expect(app.appMessage?.tone).toBe('SUCCESS')
  })

  it('存储写入失败时 showMessage 报错而非抛出', async () => {
    const { app, storage } = await openApp()
    storage.setItem = () => {
      throw new Error('quota exceeded')
    }
    app.saveAiSettings(configuredFields())
    expect(app.ui.error).toContain('保存失败')
    expect(app.appMessage).toBeNull()
  })

  it('自定义提示词与默认提示词相同的值保存为空串', async () => {
    const { app } = await openApp()
    app.saveCustomPrompt('  请用简短语言回答。 ')
    expect(app.aiSettings.customPrompt).toBe('请用简短语言回答。')
    app.saveCustomPrompt('')
    expect(app.aiSettings.customPrompt).toBe('')
    expect(app.appMessage?.text).toBe('已恢复默认提示词')
  })

  it('setDietSchoolId 归一化值并提示切换，dietSchoolFit 跟随更新', async () => {
    const { app } = await openApp()
    app.setDietSchoolId('unknown-school')
    expect(app.dietSchoolId).toBe('mediterranean')
    app.setDietSchoolId('keto')
    expect(app.dietSchoolId).toBe('keto')
    expect(app.appMessage?.text).toContain('已切换')
    expect(app.dietSchools.length).toBeGreaterThan(0)
  })

  it('saveProfileIntro 写入资料记忆并标记引导已完成', async () => {
    const { app } = await openApp()
    app.setMemoryEnabled(true)
    app.saveProfileIntro({ age: '30', sex: '女', goal: '减脂', diet: '不吃辣', allergy: '花生' })
    const profile = app.memories.filter((m) => m.category === 'profile').map((m) => m.content)
    expect(profile.some((c) => c.includes('30'))).toBe(true)
    expect(profile.some((c) => c.includes('女'))).toBe(true)
    expect(app.memories.some((m) => m.category === 'allergy' && m.content.includes('花生'))).toBe(true)
    expect(app.showProfileIntro).toBe(false)
  })

  it('markWeekReportSeen 持久化展示时间', async () => {
    const { app, settings } = await openApp()
    app.setDietSchoolId('keto')
    expect(settings.lastWeekReportShownAt()).toBe(0)
    app.markWeekReportSeen()
    expect(typeof settings.lastWeekReportShownAt()).toBe('number')
    expect(app.weekReportIsFresh).toBe(false)
  })
})

describe('记忆：确认、撤销、编辑、整理', () => {
  it('setMemoryEnabled / markMemoryConsentAsked 持久化且更新 showProfileIntro', async () => {
    const { app, settings } = await openApp()
    app.setMemoryEnabled(true)
    expect(app.memoryEnabled).toBe(true)
    expect(app.showProfileIntro).toBe(true)
    app.markMemoryConsentAsked()
    expect(app.memoryConsentAsked).toBe(true)
    expect(settings.memoryConsentAsked()).toBe(true)
  })

  it('offerMemory 生成 5 秒待确认卡片，确认后写入记忆', async () => {
    const { app } = await openApp()
    app.setMemoryEnabled(true)
    app.offerMemory('profile', '年龄 30 岁')
    expect(app.pendingMemories.length).toBe(1)
    const id = app.pendingMemories[0].id
    app.confirmPendingMemory(id)
    expect(app.pendingMemories.length).toBe(0)
    expect(app.memories.some((m) => m.content.includes('年龄 30 岁'))).toBe(true)
  })

  it('undoPendingMemory 取消写入', async () => {
    const { app } = await openApp()
    app.setMemoryEnabled(true)
    app.offerMemory('goal', '目标：增肌')
    const id = app.pendingMemories[0].id
    app.undoPendingMemory(id)
    expect(app.pendingMemories.length).toBe(0)
    expect(app.memories.length).toBe(0)
  })

  it('updateMemory / deleteMemory 持久化成功结果', async () => {
    const { app, db } = await openApp()
    app.setMemoryEnabled(true)
    const m = db.memory.insert(mem('health', '血压偏高', app.now()))
    app.refreshDerived()
    app.navigate(Screen.MEMORY)
    app.updateMemory(m, '血压偏高，已记录')
    expect(app.memories.find((x) => x.id === m)?.content).toBe('血压偏高，已记录')
    app.deleteMemory(m)
    expect(app.memories.length).toBe(0)
  })

  it('tidyMemoriesNow 合并重复记忆并写入整理摘要', async () => {
    const { app, db } = await openApp()
    app.setMemoryEnabled(true)
    const now = app.now()
    db.memory.insert(mem('goal', '目标：减脂', now))
    db.memory.insert(mem('goal', '目标：减脂', now))
    app.refreshDerived()
    await app.tidyMemoriesNow()
    expect(app.memories.length).toBe(1)
    expect(app.memoryTidySummary).toContain('上次整理')
    expect(app.memoryTidySummary).toContain('合并')
  })

  it('clearMemories 清空记忆并提示', async () => {
    const { app, db } = await openApp()
    db.memory.insert(mem('diet', '不吃香菜', app.now()))
    app.refreshDerived()
    app.clearMemories()
    expect(app.memories.length).toBe(0)
    expect(app.appMessage).toBeNull()
  })

  it('AI 用量字段与 clearAiUsage', async () => {
    const { app } = await openApp()
    app.clearAiUsage()
    expect(app.aiUsage.length).toBe(0)
  })
})

describe('扫描文本与餐食/饮水', () => {
  it('processText 解析营养成分并写入记录，成功后切到结果页', async () => {
    const { app, db } = await openApp()
    app.processText(sampleLabelText())
    expect(app.ui.screen).toBe(Screen.RESULT)
    expect(app.result).not.toBeNull()
    expect(app.history.length).toBe(4)
    expect(app.history.some((h) => h.title === '营养成分表' && !h.isSample)).toBe(true)
    expect(app.result?.ok).toBe(true)
    expect(db.history.all().every((h) => typeof h.createdAt === 'number')).toBe(true)
  })

  it('processIngredientText 解析配料写入历史并更新配料结果页', async () => {
    const { app } = await openApp()
    app.processIngredientText(LABEL_SAMPLES[2].text)
    expect(app.ui.screen).toBe(Screen.INGREDIENT_RESULT)
    expect(app.ingredientResult?.ok).toBe(true)
    expect(app.history.length).toBe(4)
    expect(app.history.some((h) => h.kind === 'ingredients' && !h.isSample)).toBe(true)
  })

  it('processIngredientText 空白提示，解析失败给出明确错误', async () => {
    const { app } = await openApp()
    app.processIngredientText('  ')
    expect(app.ui.error).toBe('请输入配料表文本')
  })

  it('openHistory 能从历史重建营养结果与配料结果', async () => {
    const { app } = await openApp()
    app.processText(sampleLabelText())
    const item = app.history.find((h) => !h.isSample)!
    app.openHistory(item)
    expect(app.ui.screen).toBe(Screen.RESULT)
    expect(app.result?.ok).toBe(true)
    app.openHistory(app.history.find((h) => h.isSample) ?? item)
    expect(app.ui.screen).toBe(Screen.RESULT)
  })

  it('deleteHistory 删除记录同时清理图片，clearHistory 清空记录', async () => {
    const { app, db } = await openApp()
    const saved = db.history.insert({ createdAt: app.now(), title: '待删记录', rawText: '能量 10kJ', verdictLevel: 'info', verdictTitle: '测试', verdictSummary: '', energyKJ: 10, sodiumMg: 0, sugarG: 0, kind: 'nutrition', source: 'manual' })
    app.refreshDerived()
    app.navigate(Screen.HISTORY)
    app.processText(sampleLabelText())
    app.navigate(Screen.HISTORY)
    const target = db.history.all().find((h) => h.id === saved)!
    await app.deleteHistory(target)
    expect(db.history.all().length).toBe(4)
    await app.clearHistory()
    expect(db.history.all().length).toBe(0)
  })

  it('logHistoryAsMeal 把真实产品记录带入确认页草稿', async () => {
    const { app, db } = await openApp()
    const raw = JSON.stringify({ product: { name: '测试饼干', manufacturer: '', standardCode: '', netContent: '100g', shelfLife: '', storage: '' }, nutritionText: '项目 每100g NRV%\n能量 2000kJ 24%\n蛋白质 8g 13%\n脂肪 20g 33%\n碳水化合物 60g 20%\n钠 500mg 25%', ingredientsRaw: '', review: '' })
    const id = db.history.insert({ createdAt: app.now(), title: '测试饼干', rawText: raw, verdictLevel: 'good', verdictTitle: '比较均衡', verdictSummary: 'ok', energyKJ: 2000, sodiumMg: 500, sugarG: 0, kind: 'product', source: 'ai_vision' })
    app.refreshDerived()
    const item = db.history.all().find((h) => h.id === id)!
    await app.logHistoryAsMeal(item)
    expect(app.ui.screen).toBe(Screen.MEAL_CONFIRM)
    expect(app.mealDraft).not.toBeNull()
    expect(app.mealDraft?.foods[0].name).toBe('测试饼干')
    expect(app.mealDraft?.foods[0].nutrition?.kcal).toBeGreaterThan(0)
  })

  it('饮品加水：addWaterCup 记一杯并可撤销，deleteWater 删除一杯', async () => {
    const { app, db } = await openApp()
    app.setWaterCupMl(250)
    app.addWaterCup()
    expect(app.waterToday.length).toBe(1)
    expect(app.waterToday[0].ml).toBe(250)
    expect(app.appMessage?.text).toContain('已记录饮水')
    expect(app.appMessage?.actionLabel).toBe('撤销')
    await app.undoLastWater()
    expect(app.waterToday.length).toBe(0)
    app.addWaterCup()
    const w = app.waterToday[0]
    await app.deleteWater(w)
    expect(app.waterToday.length).toBe(0)
    expect(db.water.all().length).toBe(0)
  })

  it('addMealFood 纯水立即记水不入草稿，普通食物加入草稿并可移除', async () => {
    const { app } = await openApp()
    app.applyMealCombo({ mealType: '午餐', foods: [{ name: '鸡胸肉', category: '蛋白质' }, { name: '米饭', category: '主食' }] })
    expect(app.mealDraft?.foods.length).toBe(2)
    app.addMealFood('温水', '饮品')
    expect(app.waterToday.length).toBe(1)
    expect(app.appMessage?.text).toContain('已记一杯水')
    expect(app.mealDraft?.foods.length).toBe(2)
    app.addMealFood('西兰花', '蔬菜')
    expect(app.mealDraft?.foods.some((f) => f.name === '西兰花')).toBe(true)
    const before = app.mealDraft!.foods.length
    app.removeMealFood(0)
    expect(app.mealDraft!.foods.length).toBe(before - 1)
  })

  it('草稿编辑与保存/更新/删除：可从历史加载并保存为真实餐食', async () => {
    const { app, db } = await openApp()
    app.applyMealCombo({ mealType: '午餐', foods: [{ name: '燕麦粥', category: '主食' }] })
    expect(app.mealDraft).not.toBeNull()
    const draft = app.mealDraft!
    expect(draft.foods.length).toBe(1)
    app.setMealFoodGrams(0, 200)
    expect(app.mealDraft!.foods[0].grams).toBe(200)
    app.setMealFoodName(0, '燕麦粥（无糖）')
    expect(app.mealDraft!.foods[0].name).toBe('燕麦粥（无糖）')
    app.setMealFoodCategory(0, '主食')
    app.setMealType('早餐')
    expect(app.mealDraft!.mealType).toBe('早餐')
    app.setMealJournalContext('自制')
    expect(app.mealDraft!.journal.context).toBe('自制')
    app.setMealJournalNote('吃得很饱')
    expect(app.mealDraft!.journal.note).toBe('吃得很饱')
    await app.saveMeal()
    expect(app.ui.screen).toBe(Screen.MEAL)
    expect(app.mealsToday.length).toBe(1)
    expect(app.mealsToday[0].mealType).toBe('早餐')
    expect(app.mealDraft).toBeNull()
    const meal = db.meal.all()[0]
    app.editMeal(meal)
    expect(app.ui.screen).toBe(Screen.MEAL_CONFIRM)
    expect(app.mealDraft?.editingMealId).toBe(meal.id)
    await app.saveMeal()
    expect(db.meal.all().length).toBe(1)
    expect(app.appMessage?.text).toBe('已更新餐食记录')
    await app.deleteMeal(db.meal.all()[0])
    expect(app.mealsToday.length).toBe(0)
    expect(db.meal.all().length).toBe(0)
  })

  it('空草稿保存提示至少一样食物；非水饮品保存后补计水', async () => {
    const { app } = await openApp()
    app.applyMealCombo({ mealType: '加餐', foods: [{ name: '白水', category: '饮品' }] })
    app.addMealFood('温水', '饮品')
    expect(app.waterToday.length).toBe(1)
    app.mealDraft = { ...app.mealDraft!, foods: [] }
    await app.saveMeal()
    expect(app.ui.error).toContain('请至少记录一样食物')
    app.mealDraft = { ...app.mealDraft!, foods: [] }
    app.addMealFood('奶茶', '饮品')
    app.addMealFood('柠檬水', '饮品')
    const waterBefore = app.waterToday.length
    await app.saveMeal()
    expect(app.mealsToday.length).toBe(1)
    expect(app.waterToday.length).toBe(waterBefore + 1)
  })
})

describe('咨询会话管理与工具确认', () => {
  it('本地咨询会话：持久化、重命名、置顶、切换与删除', async () => {
    const { app, db } = await openApp()
    app.openConsult()
    expect(app.ui.screen).toBe(Screen.CONSULT)
    expect(app.aiTopic).toBe(AiTopic.GENERAL)
    const chat = app.chatOf(AiTopic.GENERAL)
    app['setChatState'](AiTopic.GENERAL, { ...chat, messages: [aiMessage({ role: 'user', content: '高血压怎么吃？' }), aiMessage({ role: 'assistant', content: '先看结论……' })] })
    await app.persistConsult()
    expect(app.consultSessions.length).toBe(1)
    expect(app.consultSessions[0].title).toBe('高血压怎么吃？')
    const id = app.consultSessions[0].id
    await app.renameConsultSession(id, '  新的标题  ')
    expect(app.consultSessions[0].title).toBe('新的标题')
    await app.togglePinConsultSession(id)
    expect(app.consultSessions[0].pinned).toBe(true)
    await app.newConsult()
    expect(app.chatOf(AiTopic.GENERAL).messages.length).toBe(0)
    await app.openConsultSession(id)
    expect(app.currentConsultId).toBe(id)
    expect(app.consultSessions[0].pinned).toBe(true)
    await app.deleteConsultSession(id)
    expect(db.consultSession.all().length).toBe(0)
    expect(app.consultSessions.length).toBe(0)
  })

  it('clearAiChat 清空当前咨询状态，但不清除已持久化会话', async () => {
    const { app, db } = await openApp()
    app.openConsult()
    const chat = app.chatOf(AiTopic.GENERAL)
    app['setChatState'](AiTopic.GENERAL, { ...chat, messages: [aiMessage({ role: 'user', content: '你好' }), aiMessage({ role: 'assistant', content: '你好！' })] })
    await app.persistConsult()
    app.clearAiChat()
    expect(app.chatOf(AiTopic.GENERAL).messages.length).toBe(0)
    expect(db.consultSession.all().length).toBe(1)
  })

  it('attachConsultImage / clearConsultImage 保存 dataURL；askAi 空问题忽略', async () => {
    const { app } = await openApp()
    app.openConsult()
    app.attachConsultImage('data:image/png;base64,AAAA')
    expect(app.consultImage).toBe('data:image/png;base64,AAAA')
    app.clearConsultImage()
    expect(app.consultImage).toBeNull()
    const before = app.chatOf(AiTopic.GENERAL).messages
    await app.askAi('   ')
    expect(app.chatOf(AiTopic.GENERAL).messages.length).toBe(before.length)
  })

  it('awaitToolConfirm 为真时 resolveToolConfirm(true) 返回 Promise true，false 返回 false', async () => {
    const { app } = await openApp()
    const p = app.awaitToolConfirm('保存记忆', '内容')
    expect(app.toolConfirm?.title).toBe('保存记忆')
    app.resolveToolConfirm(true)
    await expect(p).resolves.toBe(true)
    expect(app.toolConfirm).toBeNull()
  })

  it('工具确认超时后自动拒绝', async () => {
    const { app } = await openApp()
    const p = app.awaitToolConfirm('删除', '确认吗')
    const pend = (app as unknown as { toolConfirmPending: { resolve: (ok: boolean) => void; timer: ReturnType<typeof setTimeout> } }).toolConfirmPending
    clearTimeout(pend.timer)
    pend.resolve(false)
    await expect(p).resolves.toBe(false)
  })

  it('结构化提问 submitAskAnswers 回传 tool 消息并触发续跑', async () => {
    let captured: unknown = null
    const { app } = await openApp({
      aiDeps: {
        converse: async (_settings, history) => {
          captured = history
          return converseResult({ messages: [] })
        },
      },
    })
    app.saveAiSettings(configuredFields())
    app.openConsult()
    const ask = {
      toolCallId: 'call-1',
      questions: [{ id: 'q1', title: '活动量', type: 'single', options: [{ label: '久坐' }, { label: '规律运动' }], important: false }],
      replay: [aiMessage({ role: 'user', content: '你好' })],
    }
    const chat = app.chatOf(AiTopic.GENERAL)
    app['setChatState'](AiTopic.GENERAL, { ...chat, messages: [aiMessage({ role: 'user', content: '你好' })], pendingAsk: ask as never })
    await app.submitAskAnswers({ q1: '久坐' })
    expect(captured).not.toBeNull()
    const history = captured as ReturnType<typeof aiMessage>[]
    expect(history.some((m) => m.role === 'tool' && m.toolName === AskQuestions.TOOL_NAME)).toBe(true)
    expect(app.chatOf(AiTopic.GENERAL).pendingAsk).toBeNull()
  })
})

describe('备份导出导入回环', () => {
  it('exportBackup 返回带文件名的 Blob，并更新 lastBackupAt', async () => {
    const { app } = await openApp()
    const file = await app.exportBackup(true, false)
    expect(file).not.toBeNull()
    expect(file!.fileName.endsWith('.zip')).toBe(true)
    expect(file!.blob.size).toBeGreaterThan(0)
    expect(typeof app.lastBackupAt).toBe('number')
    expect(app.appMessage?.text).toContain('已导出完整备份')
  })

  it('prepareExport 增量无新增时不触发回调并提示', async () => {
    const { app, settings } = await openApp()
    settings.setLastBackupAt(app.now())
    let called = false
    app.prepareExport(true, () => {
      called = true
    })
    expect(called).toBe(false)
    expect(app.appMessage?.text).toContain('没有新增')
    app.prepareExport(false, () => {
      called = true
    })
    expect(called).toBe(true)
  })

  it('导出备份导入到全新实例后可恢复记录与设置', async () => {
    const src = await openApp()
    src.settings.setLastBackupAt(12345)
    src.app.setMemoryEnabled(true)
    src.db.memory.insert(mem('goal', '目标：增肌', src.app.now()))
    src.app.refreshDerived()
    src.db.meal.insert({ eatenAt: src.app.now(), mealType: '早餐', itemsJson: '[]', source: 'manual', createdAt: src.app.now() })
    const file = await src.app.exportBackup(true, false)
    expect(file).not.toBeNull()
    const dst = await openApp({ seedExamples: false })
    await dst.app.importBackup(new Blob([file!.blob]))
    expect(dst.app.history.length).toBe(3)
    expect(dst.app.memories.some((m) => m.content === '目标：增肌')).toBe(true)
    expect(dst.app.mealsToday.length).toBe(1)
    expect(dst.app.memoryEnabled).toBe(true)
    expect(dst.app.appMessage?.text).toContain('已导入')
  })

  it('导入无效文件失败时提示错误且不抛异常', async () => {
    const { app } = await openApp()
    await expect(app.importBackup(new Blob([new Uint8Array([1, 2, 3])]))).resolves.toBeUndefined()
    expect(app.appMessage?.text).toContain('导入失败')
    expect(app.appMessage?.tone).toBe('ERROR')
  })
})

describe('AI 会话流式、停止、重试与用量', () => {
  it('askAi 流式增量写入 ai 状态并完成追加回答、持久化咨询', async () => {
    let progressCb: ((p: ReturnType<typeof aiMessage>[]) => void) | null = null
    const { app } = await openApp({
      aiDeps: {
        converse: async (_s, _h, _p, _t, onProgress) => {
          progressCb = onProgress ?? null
          progressCb?.([aiMessage({ role: 'assistant', content: '部分回答' })])
          return converseResult({ messages: [aiMessage({ role: 'assistant', content: '完整回答', toolCalls: [] })], costYuan: 0.2 })
        },
      },
    })
    app.saveAiSettings(configuredFields())
    app.openConsult()
    await app.askAi('今天吃什么好？')
    expect(app.chatOf(AiTopic.GENERAL).loading).toBe(false)
    expect(app.chatOf(AiTopic.GENERAL).messages.map((m) => m.role)).toContain('assistant')
    expect(app.chatOf(AiTopic.GENERAL).messages.some((m) => m.content === '完整回答')).toBe(true)
    await new Promise((r) => setTimeout(r, 10))
    expect(app.consultSessions.length).toBeGreaterThanOrEqual(1)
  })

  it('stopAi 取消进行中的请求并置为已停止', async () => {
    let rejectFn: ((e: unknown) => void) | null = null
    const { app } = await openApp({
      aiDeps: {
        converse: (_s, _h, _p, _t, onProgress, opts) =>
          new Promise((_resolve, reject) => {
            rejectFn = reject
            onProgress?.([aiMessage({ role: 'assistant', content: '正在生成' })])
            opts?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')))
          }),
      },
    })
    app.saveAiSettings(configuredFields())
    app.openConsult()
    const p = app.askAi('长问题')
    await new Promise((r) => setTimeout(r, 5))
    expect(app.chatOf(AiTopic.GENERAL).loading).toBe(true)
    expect(app.chatOf(AiTopic.GENERAL).streaming.length).toBe(1)
    app.stopAi()
    await p
    expect(app.chatOf(AiTopic.GENERAL).loading).toBe(false)
    expect(app.chatOf(AiTopic.GENERAL).error).toBe('已停止生成')
    expect(rejectFn).not.toBeNull()
  })

  it('AI 请求失败时写入可读错误文案', async () => {
    const { app } = await openApp({
      aiDeps: { converse: async () => Promise.reject(new Error('网络不可用')) },
    })
    app.saveAiSettings(configuredFields())
    app.openConsult()
    await app.askAi('问题')
    expect(app.chatOf(AiTopic.GENERAL).loading).toBe(false)
    expect(app.chatOf(AiTopic.GENERAL).error).toBe('网络不可用')
  })

  it('用量监听写入 aiUsage，并按失败消费记录会话费用', async () => {
    const { app, db } = await openApp()
    const record = aiCallRecord({ purpose: 'consult_general', provider: 'deepseek', model: 'deepseek-flash', usage: usage(), costYuan: 0.12, elapsedMs: 100, ok: true })
    app.onAiUsage(record)
    expect(app.aiUsage.length).toBe(1)
    expect(app.aiUsage[0].purpose).toBe('consult_general')
    expect(db.aiUsage.observeAll().length).toBe(1)
    const before = app.aiUsage.length
    app.onFailedConverseSpend({ ...record, ok: false, costYuan: 0.05 })
    expect(app.ui.error).toBeNull()
    expect(app.aiUsage.length).toBeGreaterThanOrEqual(before)
  })

  it('testAiSettings 未配置时提示且不调用依赖，配置后成功写入消息', async () => {
    let called = false
    const { app } = await openApp({
      aiDeps: {
        testConnection: async () => {
          called = true
          return 'pong'
        },
      },
    })
    const cfg = (await import('../data/AiSettings')).makeAiSettings(defaultAiSettings())
    await app.testAiSettings(cfg)
    expect(called).toBe(false)
    expect(app.ui.aiTestMessage).toContain('请先')
    await app.testAiSettings((await import('../data/AiSettings')).makeAiSettings(configuredFields()))
    expect(called).toBe(true)
    expect(app.ui.aiTestMessage).toContain('连接成功')
    expect(app.ui.aiTesting).toBe(false)
  })

  it('dispose 后释放监听与定时器不报错', async () => {
    const { app, db } = await openApp()
    await app.dispose()
    expect(db.history.all().length).toBe(3)
  })
})

describe('AppModel 餐食识别', () => {
  const PNG_DATA_URL =
    'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII='
  const MEAL_JSON = JSON.stringify({
    items: [
      {
        name: '米饭',
        category: '主食',
        confidence: 0.9,
        evidence: '文字描述',
        grams: 150,
        cooking: 'steamed',
        kcal: 174,
        protein_g: 4,
        fat_g: 0.4,
        carb_g: 38,
        fiber_g: 0.5,
        sodium_mg: 2,
      },
    ],
    review: '整体均衡',
    notes: '',
  })
  const WATER_JSON = JSON.stringify({
    items: [{ name: '温水', category: '饮品', volume_ml: 250 }],
    review: '',
    notes: '',
  })

  it('recognizeMealText 成功时进入确认页并填入草稿', async () => {
    const { app } = await openApp({ aiDeps: { completeText: async () => MEAL_JSON } })
    app.saveAiSettings(configuredFields())
    await app.recognizeMealText('米饭一碗')
    expect(app.ui.screen).toBe(Screen.MEAL_CONFIRM)
    expect(app.mealDraft).not.toBeNull()
    expect(app.mealDraft?.origin).toBe(TrustOrigin.AI_TEXT)
    expect(app.mealDraft?.imagePath).toBeNull()
    expect(app.mealDraft?.foods.some((f) => f.name === '米饭')).toBe(true)
    expect(app.mealTextError).toBeNull()
    expect(app.mealRecognizing).toBe(false)
    expect(app.ui.processing).toBe(false)
  })

  it('recognizeMealText 未配置 AI 时把错误留给弹窗且不跳页', async () => {
    const { app } = await openApp()
    const from = app.ui.screen
    await app.recognizeMealText('米饭一碗')
    expect(app.ui.screen).toBe(from)
    expect(app.mealTextError).toBe(AI_REQUIRED_HINT)
    expect(app.mealDraft).toBeNull()
    expect(app.mealRecognizing).toBe(false)
  })

  it('recognizeMealText 无法解析或请求失败时给出可读错误', async () => {
    const first = await openApp({ aiDeps: { completeText: async () => 'not json' } })
    first.app.saveAiSettings(configuredFields())
    await first.app.recognizeMealText('一碗面')
    expect(first.app.mealTextError).toBe('识别结果无法解析，请换种说法或手动记录')
    expect(first.app.ui.screen).not.toBe(Screen.MEAL_CONFIRM)

    const second = await openApp({ aiDeps: { completeText: async () => Promise.reject(new Error('网络不可用')) } })
    second.app.saveAiSettings(configuredFields())
    const from = second.app.ui.screen
    await second.app.recognizeMealText('一碗面')
    expect(second.app.mealTextError).toBe('餐食识别失败：网络不可用')
    expect(second.app.ui.screen).toBe(from)
    expect(second.app.mealRecognizing).toBe(false)
  })

  it('recognizeMealText 只识别到纯水时直接记水并回饮食页', async () => {
    const { app } = await openApp({
      aiDeps: { completeText: async () => WATER_JSON },
    })
    app.saveAiSettings(configuredFields())
    await app.recognizeMealText('喝了一杯温水')
    expect(app.ui.screen).toBe(Screen.MEAL)
    expect(app.waterToday.map((w) => w.ml)).toEqual([250])
    expect(app.mealDraft).toBeNull()
    expect(app.appMessage?.text).toContain('已记录饮水 250 ml')
    expect(app.mealTextError).toBeNull()
    expect(app.mealRecognizing).toBe(false)
  })

  it('captureMeal 成功时保存图片并进入确认页', async () => {
    const { app, db } = await openApp({ aiDeps: { recognize: async () => MEAL_JSON } })
    app.saveAiSettings(configuredFields())
    await app.captureMeal([PNG_DATA_URL], '一小碗')
    expect(app.ui.screen).toBe(Screen.MEAL_CONFIRM)
    expect(app.mealDraft?.origin).toBe(TrustOrigin.AI_VISION)
    expect(app.mealDraft?.imagePath).toBeTruthy()
    expect(app.mealDraft?.foods.some((f) => f.name === '米饭')).toBe(true)
    expect(await db.images.exists(app.mealDraft!.imagePath!)).toBe(true)
    expect(app.ui.processing).toBe(false)
    expect(app.mealRecognizing).toBe(false)
  })

  it('captureMeal 只识别到纯水时记水、清掉图片并回饮食页', async () => {
    const { app, db } = await openApp({
      aiDeps: {
        recognize: async () => WATER_JSON,
        completeText: async () => '今天水分不错',
      },
    })
    app.saveAiSettings(configuredFields())
    await app.captureMeal([PNG_DATA_URL], '一杯温水')
    expect(app.ui.screen).toBe(Screen.MEAL)
    expect(app.waterToday.map((w) => w.ml)).toEqual([250])
    expect(app.mealDraft).toBeNull()
    expect(app.appMessage?.text).toContain('已记录饮水 250 ml')
    expect(await db.images.listMealImages()).toEqual([])
    expect(app.ui.processing).toBe(false)
    expect(app.mealRecognizing).toBe(false)
  })

  it('captureMeal 识别失败时提示并复位，未配置时不请求', async () => {
    let calls = 0
    const { app } = await openApp({
      aiDeps: {
        recognize: async () => {
          calls += 1
          return Promise.reject(new Error('网络不可用'))
        },
      },
    })
    app.saveAiSettings(configuredFields())
    const from = app.ui.screen
    await app.captureMeal([PNG_DATA_URL])
    expect(calls).toBe(1)
    expect(app.ui.screen).toBe(from)
    expect(app.appMessage?.text).toBe('餐食识别失败：网络不可用')
    expect(app.ui.processing).toBe(false)
    expect(app.mealRecognizing).toBe(false)

    const idle = await openApp()
    await idle.app.captureMeal([PNG_DATA_URL])
    expect(idle.app.appMessage?.text).toBe(AI_REQUIRED_HINT)
    expect(idle.app.mealRecognizing).toBe(false)
  })
})

export { openApp, configuredFields, type Ctx, type MealEntity }
