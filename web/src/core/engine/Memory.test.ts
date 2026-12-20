import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { MemoryCategory, MemoryDigest, MemoryRules } from './Memory'
import type { MemoryEntry } from './Memory'

describe('MemoryTest', () => {
  let now = 1_700_000_000_000

  beforeEach(() => {
    // 固定时钟并冻结 Date.now，让「3 天前 / 昨天」的摘要断言可确定性复现。
    now = 1_700_000_000_000
    vi.spyOn(Date, 'now').mockImplementation(() => now)
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  const entry = (
    id: number,
    content: string,
    category: string = MemoryCategory.HEALTH,
    lastSeenAt: number = now,
    mentions: number = 1
  ): MemoryEntry => ({
    id,
    category,
    content,
    firstSeenAt: lastSeenAt,
    lastSeenAt,
    mentions
  })

  // ---------------- MemoryCategory ----------------

  test('category_allAndLabelAndValidity', () => {
    expect(MemoryCategory.all).toHaveLength(9)
    expect(MemoryCategory.all).toEqual([
      MemoryCategory.PROFILE,
      MemoryCategory.HEALTH,
      MemoryCategory.GOAL,
      MemoryCategory.KNOWLEDGE,
      MemoryCategory.ALLERGY,
      MemoryCategory.STAGE,
      MemoryCategory.DIET,
      MemoryCategory.LOG,
      MemoryCategory.FAMILY
    ])
    expect(MemoryCategory.label(MemoryCategory.PROFILE)).toBe('个人信息')
    expect(MemoryCategory.label(MemoryCategory.HEALTH)).toBe('健康状况')
    expect(MemoryCategory.label(MemoryCategory.ALLERGY)).toBe('过敏与不耐受')
    expect(MemoryCategory.label(MemoryCategory.DIET)).toBe('饮食限制与口味')
    expect(MemoryCategory.label('未知分类')).toBe('未知分类')
    for (const category of MemoryCategory.all) {
      expect(MemoryCategory.isValid(category), category).toBe(true)
    }
    expect(MemoryCategory.isValid('unknown')).toBe(false)
  })

  // ---------------- nutritionAlerts ----------------

  test('noMemory_noAlerts', () => {
    expect(MemoryRules.nutritionAlerts([], 900.0, 40.0, 20.0, 3000.0)).toEqual([])
  })

  test('sodium_thresholds', () => {
    const m = [entry(1, '高血压，需要少盐')]

    const bad = MemoryRules.nutritionAlerts(m, 620.0, null, null, null, 31)
    expect(bad).toHaveLength(1)
    expect(bad[0].level).toBe('bad')
    expect(bad[0].title).toBe('钠偏高')
    expect(bad[0].memoryId).toBe(1)
    expect(bad[0].detail).toContain('620')
    expect(bad[0].detail).toContain('31%')
    expect(bad[0].detail).toContain('高血压')

    const warn = MemoryRules.nutritionAlerts(m, 450.0, null, null, null)
    expect(warn).toHaveLength(1)
    expect(warn[0].level).toBe('warn')
    expect(warn[0].title).toBe('钠略高')

    expect(MemoryRules.nutritionAlerts(m, 300.0, null, null, null)).toEqual([])
    expect(MemoryRules.nutritionAlerts(m, null, null, null, null)).toEqual([])
  })

  test('sugar_thresholds', () => {
    const m = [entry(2, '糖尿病，需要控糖')]

    const bad = MemoryRules.nutritionAlerts(m, null, 16.0, null, null, null, 16)
    expect(bad).toHaveLength(1)
    expect(bad[0].level).toBe('bad')
    expect(bad[0].title).toBe('糖偏高')
    expect(bad[0].detail).toContain('16')

    const warn = MemoryRules.nutritionAlerts(m, null, 11.0, null, null)
    expect(warn[0].level).toBe('warn')
    expect(warn[0].title).toBe('糖略高')

    expect(MemoryRules.nutritionAlerts(m, null, 8.0, null, null)).toEqual([])
  })

  test('saturatedFat_andEnergy', () => {
    const fat = [entry(3, '减脂，控制体重')]
    const sat = MemoryRules.nutritionAlerts(fat, null, null, 6.0, null)
    expect(sat).toHaveLength(1)
    expect(sat[0].level).toBe('warn')
    expect(sat[0].title).toBe('饱和脂肪偏高')

    const energy = MemoryRules.nutritionAlerts(fat, null, null, null, 1700.0)
    expect(energy).toHaveLength(1)
    expect(energy[0].title).toBe('能量偏高')
    expect(energy[0].detail).toContain('1700')

    // 能量没到阈值
    expect(MemoryRules.nutritionAlerts(fat, null, null, null, 1200.0)).toEqual([])

    // 增肌（蛋白类）不是减重目标，高能量不产生提醒
    const muscle = [entry(4, '增肌，要多补充蛋白质')]
    expect(MemoryRules.nutritionAlerts(muscle, null, null, null, 2000.0)).toEqual([])
  })

  test('keywordBased_ignoresCategory', () => {
    // 分类写 GOAL，但内容其实是高血压 → 仍按钠提醒
    const m = [entry(5, '高血压', MemoryCategory.GOAL)]
    expect(MemoryRules.nutritionAlerts(m, 700.0, null, null, null)).toHaveLength(1)
  })

  test('oneAlertPerMemory_picksHighestSeverity', () => {
    // 同一条记忆同时命中钠（bad）和糖（bad），只保留一条，按固定优先级取钠
    const m = [entry(6, '高血压 糖尿病')]
    const alerts = MemoryRules.nutritionAlerts(m, 700.0, 20.0, null, null)
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[0].title).toBe('钠偏高')
  })

  test('noKeyword_noAlert_evenIfHigh', () => {
    const m = [entry(7, '喜欢尝试各种零食')]
    expect(MemoryRules.nutritionAlerts(m, 900.0, 30.0, 20.0, 3000.0)).toEqual([])
  })

  test('alerts_sortedByLevelThenMemoryId', () => {
    const m = [
      entry(10, '少盐'), // warn
      entry(11, '控糖'), // bad
      entry(12, '低盐') // warn
    ]
    const alerts = MemoryRules.nutritionAlerts(m, 450.0, 20.0, null, null)
    // id10 钠 warn、id11 糖 bad、id12 钠 warn
    expect(alerts).toHaveLength(3)
    expect(alerts[0].memoryId).toBe(11) // bad 最前
    expect(alerts[0].level).toBe('bad')
    expect(alerts[1].memoryId).toBe(10) // 同 warn 按 id 升序
    expect(alerts[2].memoryId).toBe(12)
  })

  // ---------------- ingredientAlerts ----------------

  test('allergy_single', () => {
    const m = [entry(20, '对花生过敏', MemoryCategory.ALLERGY)]
    const alerts = MemoryRules.ingredientAlerts(m, '小麦粉、花生、白砂糖')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[0].title).toContain('花生')
    expect(alerts[0].detail).toContain('花生')
  })

  test('allergy_multipleMergedIntoOne', () => {
    const m = [entry(21, '对花生和牛奶过敏', MemoryCategory.ALLERGY)]
    const alerts = MemoryRules.ingredientAlerts(m, '花生、全脂奶粉')
    expect(alerts, '多个过敏原应合并为一条').toHaveLength(1)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[0].title).toContain('花生')
    expect(alerts[0].title).toContain('牛奶')
  })

  test('allergy_keywordFromContentNotCategory', () => {
    // 分类是 HEALTH，但内容写了过敏 → 仍按过敏原匹配
    const m = [entry(22, '孩子对芒果过敏', MemoryCategory.HEALTH)]
    expect(MemoryRules.ingredientAlerts(m, '芒果果肉')).toHaveLength(1)
  })

  test('nutritionOnlyMemory_doesNotTouchIngredients', () => {
    const m = [entry(23, '高血压，需要少盐')]
    expect(MemoryRules.ingredientAlerts(m, '花生、猪肉、全脂奶粉')).toEqual([])
  })

  test('vegetarian_flagsAnimalIngredients', () => {
    const m = [entry(24, '素食', MemoryCategory.DIET)]
    const alerts = MemoryRules.ingredientAlerts(m, '猪肉、鸡肉、食用盐')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('warn')
    expect(alerts[0].title).toBe('含动物性成分')
  })

  test('vegetarian_avoidsFalsePositives', () => {
    const m = [entry(25, '纯素', MemoryCategory.DIET)]
    expect(MemoryRules.ingredientAlerts(m, '肉桂、芒果果肉、食用盐')).toEqual([])
  })

  test('lactoseIntolerance', () => {
    const m = [entry(26, '乳糖不耐', MemoryCategory.HEALTH)]
    const alerts = MemoryRules.ingredientAlerts(m, '全脂乳粉、白砂糖')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('warn')
    expect(alerts[0].title).toBe('含乳制品')
  })

  test('milkAllergy_isAllergyNotLactose', () => {
    const m = [entry(27, '对牛奶过敏', MemoryCategory.ALLERGY)]
    const alerts = MemoryRules.ingredientAlerts(m, '全脂乳粉')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[0].title).toContain('牛奶')
  })

  test('gout_highPurine', () => {
    const m = [entry(28, '痛风，尿酸高', MemoryCategory.HEALTH)]
    const alerts = MemoryRules.ingredientAlerts(m, '猪肝、啤酒')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('info')
    expect(alerts[0].title).toBe('可能含高嘌呤食材')
  })

  test('ingredient_oneAlertPerMemory', () => {
    // 同一条记忆既能判过敏又能判素食 → 只保留严重度更高的过敏
    const m = [entry(29, '素食，对花生过敏', MemoryCategory.DIET)]
    const alerts = MemoryRules.ingredientAlerts(m, '花生、猪肉')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[0].title).toContain('过敏原')
  })

  test('ingredient_sortedByLevelThenMemoryId', () => {
    const m = [
      entry(30, '痛风', MemoryCategory.HEALTH), // info
      entry(31, '对花生过敏', MemoryCategory.ALLERGY), // bad
      entry(32, '素食', MemoryCategory.DIET) // warn
    ]
    const alerts = MemoryRules.ingredientAlerts(m, '猪肝、花生、猪肉')
    expect(alerts).toHaveLength(3)
    expect(alerts[0].memoryId).toBe(31)
    expect(alerts[0].level).toBe('bad')
    expect(alerts[1].memoryId).toBe(32)
    expect(alerts[1].level).toBe('warn')
    expect(alerts[2].memoryId).toBe(30)
    expect(alerts[2].level).toBe('info')
  })

  test('ingredient_emptyText_noAlerts', () => {
    const m = [entry(33, '对花生过敏')]
    expect(MemoryRules.ingredientAlerts(m, '   ')).toEqual([])
  })

  // ---------------- MemoryDigest ----------------

  test('digest_empty', () => {
    expect(MemoryDigest.build([])).toBe('')
  })

  test('digest_format_andOrder', () => {
    const day = 86_400_000
    const entries = [
      entry(40, '高血压，需要少盐', MemoryCategory.HEALTH, now - 3 * day, 2),
      entry(41, '减脂', MemoryCategory.GOAL, now - day, 1)
    ]
    const text = MemoryDigest.build(entries)
    expect(text.startsWith('用户记忆（共 2 条）：'), text).toBe(true)
    expect(text.includes('[健康状况] 高血压，需要少盐（3天前提到，共2次）'), text).toBe(true)
    expect(text.includes('[饮食目标] 减脂（昨天提到）'), text).toBe(true)
    // 分类顺序：健康状况在饮食目标之前
    expect(text.indexOf('[健康状况]') < text.indexOf('[饮食目标]'), text).toBe(true)
    // mentions==1 不显示“共1次”
    expect(text.includes('共1次'), text).toBe(false)
  })

  test('digest_truncationKeepsEachCategory', () => {
    const day = 86_400_000
    const entries: MemoryEntry[] = []
    let id = 100
    for (let i = 0; i < 30; i++) {
      entries.push(entry(id++, '高血压', MemoryCategory.HEALTH, now - (i + 1) * day))
    }
    for (let i = 0; i < 30; i++) {
      entries.push(entry(id++, '减脂', MemoryCategory.GOAL, now - (i + 1) * day))
    }
    const maxChars = 160
    const text = MemoryDigest.build(entries, maxChars)
    expect(text.length, `length=${text.length}`).toBeLessThanOrEqual(maxChars)
    expect(text.includes('[健康状况]'), text).toBe(true)
    expect(text.includes('[饮食目标]'), text).toBe(true)
    expect(text.includes('…'), text).toBe(true)
  })

  test('digest_smallMaxChars_staysWithinBudget', () => {
    const day = 86_400_000
    const entries = Array.from({ length: 20 }, (_, it) =>
      entry(200 + it, '高血压，需要长期少盐低脂饮食', MemoryCategory.HEALTH, now - (it + 1) * day, 3)
    )
    for (const maxChars of [10, 30, 60, 120]) {
      const text = MemoryDigest.build(entries, maxChars)
      expect(text.length, `max=${maxChars} length=${text.length} text=${text}`).toBeLessThanOrEqual(maxChars)
    }
  })

  test('digest_unknownCategoryUsesKey', () => {
    const text = MemoryDigest.build([entry(300, '自定义内容', 'custom')])
    expect(text.includes('[custom] 自定义内容'), text).toBe(true)
  })

  test('allergy_needsExplicitAllergyEvidence', () => {
    // 只是「常喝牛奶」不是过敏史，不能弹出 bad 级「你记录过对牛奶过敏」
    const m = [entry(31, '早餐习惯喝牛奶、吃一个鸡蛋', MemoryCategory.PROFILE)]
    const alerts = MemoryRules.ingredientAlerts(m, '生牛乳、全脂乳粉、鸡蛋')
    expect(alerts.some((alert) => alert.level === 'bad')).toBe(false)
  })

  test('allergy_familyMemoryDoesNotApplyToUser', () => {
    const m = [entry(32, '孩子对牛奶过敏', MemoryCategory.FAMILY)]
    expect(MemoryRules.ingredientAlerts(m, '全脂乳粉')).toEqual([])
  })
})
