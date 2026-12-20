import { describe, expect, test } from 'vitest'
import { isComplete, NutritionLabelFocus } from './NutritionLabelFocus'

/** 对应 Kotlin `HealthRulesTest.kt` 的 `NutritionLabelFocusTest`。 */
describe('NutritionLabelFocusTest', () => {
  test('complete label has no missing items', () => {
    const r = NutritionLabelFocus.assess({
      energy: 2000.0,
      protein: 8.0,
      fat: 20.0,
      saturatedFat: 9.0,
      carb: 55.0,
      sugar: 24.0,
      sodium: 600.0
    })
    expect(isComplete(r)).toBe(true)
    expect(r.missing).toHaveLength(0)
    expect(r.sugarLevel).toBe('高（>22.5 g/100g）')
    expect(r.saturatedFatLevel).toBe('高（>5 g/100g）')
  })

  test('old label missing sugar and saturated fat is explained', () => {
    const r = NutritionLabelFocus.assess({ energy: 1500.0, protein: 5.0, fat: 10.0, carb: 60.0, sodium: 300.0 })
    expect(isComplete(r)).toBe(false)
    expect(r.missing).toEqual(['饱和脂肪', '糖'])
    expect(r.sugarLevel).toBeNull()
    expect(r.note).toContain('看不到')
    expect(r.note).toContain('不代表不合格')
  })

  test('low sugar and low saturated fat', () => {
    const r = NutritionLabelFocus.assess({ sugar: 2.0, saturatedFat: 1.0 })
    expect(r.sugarLevel?.startsWith('低')).toBe(true)
    expect(r.saturatedFatLevel?.startsWith('低')).toBe(true)
  })
})
