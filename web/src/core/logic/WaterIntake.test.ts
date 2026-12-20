/**
 * [INPUT]: 依赖 ./WaterIntake 与 ../ai/MealVision 的 MealFoodTags
 * [OUTPUT]: 验证纯水识别与计水判定（对应 Android WaterIntakeTest）
 * [POS]: WaterIntake 的 7 个用例
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { MealFoodTags } from '../ai/MealVision'
import { WaterIntake } from './WaterIntake'

describe('WaterIntake', () => {
  test('recognizesBottledWaterNames', () => {
    expect(WaterIntake.isWaterName('矿泉水')).toBe(true)
    expect(WaterIntake.isWaterName('农夫山泉饮用水', null)).toBe(true)
    expect(WaterIntake.isWaterName('苏打水')).toBe(true)
    expect(WaterIntake.isWaterName('水')).toBe(true)
    expect(WaterIntake.isWaterName('某品牌', '纯净水')).toBe(true)
    expect(WaterIntake.isWaterName('农夫山泉饮用天然水')).toBe(true)
    expect(WaterIntake.isWaterName('一杯水')).toBe(true)
  })

  test('doesNotTreatWaterCookedDishesOrFruitAsWater', () => {
    expect(WaterIntake.isWaterName('水煮鱼')).toBe(false)
    expect(WaterIntake.isWaterName('水果沙拉')).toBe(false)
    expect(WaterIntake.isWaterName('水煮牛肉')).toBe(false)
    expect(WaterIntake.isWaterName('西瓜')).toBe(false)
  })

  test('honeyWaterAndLightTeaCountAsHydrationButAreNotPureWater', () => {
    expect(WaterIntake.isWaterName('蜂蜜水')).toBe(false)
    expect(WaterIntake.isWaterName('柠檬水')).toBe(false)
    expect(WaterIntake.isWaterName('淡茶')).toBe(false)
    expect(WaterIntake.countsAsHydration('蜂蜜水')).toBe(true)
    expect(WaterIntake.countsAsHydration('一杯柠檬水')).toBe(true)
    expect(WaterIntake.countsAsHydration('淡茶')).toBe(true)
    expect(WaterIntake.countsAsHydration('无糖绿茶')).toBe(true)
  })

  test('hydratingTagFromAiCountsEvenWithoutLocalNameMatch', () => {
    expect(
      WaterIntake.countsAsHydration('温杯草本冲剂', [MealFoodTags.HYDRATING]),
    ).toBe(true)
  })

  test('milkyCoffeeJuiceSoupDoNotCountAsHydration', () => {
    expect(WaterIntake.countsAsHydration('珍珠奶茶')).toBe(false)
    expect(WaterIntake.countsAsHydration('果茶')).toBe(false)
    expect(WaterIntake.countsAsHydration('拿铁咖啡')).toBe(false)
    expect(WaterIntake.countsAsHydration('橙汁')).toBe(false)
    expect(WaterIntake.countsAsHydration('番茄汤')).toBe(false)
    expect(WaterIntake.countsAsHydration('小米粥')).toBe(false)
    expect(WaterIntake.countsAsHydration('豆浆')).toBe(false)
    // 奶茶等硬排除优先于 AI 误标
    expect(
      WaterIntake.countsAsHydration('珍珠奶茶', [MealFoodTags.HYDRATING]),
    ).toBe(false)
  })

  test('teaNamedSolidsAreNotHydrationByLocalFallback', () => {
    expect(WaterIntake.countsAsHydration('绿茶饼干')).toBe(false)
    expect(WaterIntake.countsAsHydration('红茶蛋糕')).toBe(false)
    // AI 明确标了 hydrating 时仍可信（罕见固态误标由提示词约束）
    expect(
      WaterIntake.countsAsHydration('温杯草本', [MealFoodTags.HYDRATING]),
    ).toBe(true)
  })

  test('soupWordDoesNotBlockExplicitHydratingTag', () => {
    expect(
      WaterIntake.countsAsHydration('柠檬水汤', [MealFoodTags.HYDRATING]),
    ).toBe(true)
  })
})
