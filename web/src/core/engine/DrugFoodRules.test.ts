import { describe, expect, test } from 'vitest'
import { DrugFoodRules } from './DrugFoodRules'

/** 对应 Kotlin `HealthRulesTest.kt` 的 `DrugFoodRulesTest`。 */
describe('DrugFoodRulesTest', () => {
  const memory = '健康状况：高血压，在服用华法林；血脂偏高，吃阿托伐他汀'

  test('drugs are detected from memory text', () => {
    const drugs = DrugFoodRules.drugsMentioned(memory).map((it) => it.drug)
    expect(drugs).toContain('华法林')
    expect(drugs).toContain('他汀类降脂药')
  })

  test('spinach triggers warfarin alert', () => {
    const alerts = DrugFoodRules.alerts(memory, '清炒菠菜')
    expect(alerts).toHaveLength(1)
    expect(alerts[0].ruleId).toBe('warfarin_vitk')
    expect(alerts[0].detail).toContain('稳定')
  })

  test('grapefruit triggers statin alert and is distinct from warfarin', () => {
    const alerts = DrugFoodRules.alerts(memory, '葡萄柚汁，配料：葡萄柚')
    expect(alerts.some((it) => it.ruleId === 'statin_grapefruit')).toBe(true)
    expect(alerts.some((it) => it.ruleId === 'warfarin_vitk')).toBe(false)
  })

  test('no drug in memory means no alert', () => {
    expect(DrugFoodRules.alerts('喜欢清淡饮食', '清炒菠菜')).toHaveLength(0)
  })

  test('unrelated food does not alert', () => {
    expect(DrugFoodRules.alerts(memory, '白米饭')).toHaveLength(0)
  })
})
