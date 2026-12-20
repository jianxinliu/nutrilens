import { describe, expect, test } from 'vitest'
import { DietFood } from './DietQuality'
import { GlycemicGrade } from './GlycemicIndex'
import { GlycemicRules } from './GlycemicRules'

function food(name: string, category = '主食'): DietFood {
  return DietFood(name, category)
}

/**
 * 对应 Kotlin `HealthRulesTest.kt` 中的 `MealBurdenTest`。
 * 同文件的 NutritionLabelFocusTest / ProcessingLevelTest / DrugFoodRulesTest
 * 属于其他移植子任务，不在本簇范围。
 */
describe('MealBurdenTest', () => {
  test('small portion of rice is low burden', () => {
    // 白米饭 GI 90，10 g 碳水 → GL 9，属低负荷
    const r = GlycemicRules.mealBurden([food('米饭')], 10.0)
    expect(r.grade).toBe(GlycemicGrade.LOW)
    expect(r.detail).toContain('估算')
  })

  test('large rice bowl is high burden', () => {
    const r = GlycemicRules.mealBurden([food('米饭')], 80.0)
    expect(r.grade).toBe(GlycemicGrade.HIGH)
    expect(r.detail).toContain('主食减半')
  })

  test('unknown carbs or unknown foods do not guess', () => {
    expect(GlycemicRules.mealBurden([food('米饭')], null).grade).toBeNull()
    expect(GlycemicRules.mealBurden([food('神秘料理')], 50.0).grade).toBeNull()
  })

  test('empty meal returns null grade', () => {
    expect(GlycemicRules.mealBurden([], 30.0).grade).toBeNull()
  })
})
