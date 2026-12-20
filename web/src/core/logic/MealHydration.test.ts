/**
 * [INPUT]: 依赖 ./MealHydration、../ai/MealVision 的 MealFoodItem/MealFoodTags、../engine/MealLog 的 FoodNutrition、../engine/MealNutritionEstimator 的 NutritionSource
 * [OUTPUT]: 验证饮水分流与包装标签直通（对应 Android MealHydrationTest）
 * [POS]: MealHydration 的 4 个用例
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { MealFoodItem, MealFoodTags } from '../ai/MealVision'
import { FoodNutrition } from '../engine/MealLog'
import { NutritionSource } from '../engine/MealNutritionEstimator'
import { MealHydration } from './MealHydration'
import type { MealFoodItemInit } from '../ai/MealVision'

function item(
  name: string,
  opts: { category?: string; tags?: string[]; volumeMl?: number | null } = {},
): MealFoodItem {
  const init: MealFoodItemInit = {
    name,
    category: opts.category ?? '其他',
    confidence: 0.9,
    tags: opts.tags ?? [],
    volumeMl: opts.volumeMl ?? null,
  }
  return MealFoodItem(init)
}

describe('MealHydration', () => {
  test('pureWaterGoesImmediateAndLeavesMealEmpty', () => {
    const split = MealHydration.splitRecognition([item('矿泉水', { volumeMl: 500 })], 250)
    expect(split.immediateWaterMl).toEqual([500])
    expect(split.usedCupFallback).toBe(false)
    expect(split.foodEntries).toEqual([])
  })

  test('honeyWaterStaysInMealAndDefersUntilSave', () => {
    const honey = item('蜂蜜水', {
      tags: [MealFoodTags.HYDRATING, MealFoodTags.SUGARY_DRINK],
      volumeMl: 250,
    })
    const rice = item('米饭', { category: '主食' })
    const split = MealHydration.splitRecognition([honey, rice], 200)

    expect(split.immediateWaterMl).toEqual([])
    expect(split.foodEntries).toHaveLength(2)
    expect(split.foodEntries[0]!.name).toBe('蜂蜜水')
    expect(split.foodEntries[0]!.volumeMl).toBe(250)

    expect(MealHydration.deferredWaterMl(split.foodEntries, 200)).toEqual([250])
    // 用户在确认页删掉蜂蜜水后，不再记水
    expect(
      MealHydration.deferredWaterMl(
        split.foodEntries.filter((it) => it.name !== '蜂蜜水'),
        200,
      ),
    ).toEqual([])
  })

  test('mixedMealRecordsOnlyPureWaterImmediately', () => {
    const split = MealHydration.splitRecognition(
      [
        item('白开水', { volumeMl: null }),
        item('淡茶', { tags: [MealFoodTags.HYDRATING], volumeMl: 180 }),
        item('鸡蛋', { category: '蛋白质' }),
      ],
      250,
    )
    expect(split.immediateWaterMl).toEqual([250])
    expect(split.usedCupFallback).toBe(true)
    expect(split.foodEntries.map((it) => it.name)).toEqual(['淡茶', '鸡蛋'])
    expect(MealHydration.deferredWaterMl(split.foodEntries, 250)).toEqual([180])
  })

  test('packagedLabelValuesStayExactInsteadOfBeingEstimated', () => {
    const split = MealHydration.splitRecognition(
      [
        MealFoodItem({
          name: '三明治',
          category: '主食',
          confidence: 0.9,
          grams: 120.0,
          nutritionBasis: 'label',
          aiNutrition: new FoodNutrition(286.0, 11.0, 12.0, 32.0, 0.0, 0.0),
        }),
      ],
      250,
    )
    const entry = split.foodEntries[0]!

    expect(entry.nutritionSource).toBe(NutritionSource.PACKAGED_EXACT)
    expect(entry.nutrition!.kcal).toBeCloseTo(286.0, 2)
    expect(entry.nutrition!.protein).toBeCloseTo(11.0, 2)
    expect(entry.nutrition!.fat).toBeCloseTo(12.0, 2)
    expect(entry.nutrition!.carbs).toBeCloseTo(32.0, 2)
  })
})
