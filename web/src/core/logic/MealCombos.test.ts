/**
 * [INPUT]: 依赖 ./MealCombos、./MealItemsCodec、../app/Navigation 的 mealFoodEntry、../data/Entities 的 MealEntity
 * [OUTPUT]: 无导出；同餐次重复组合、跨餐次不合并、单次不成组、损坏记录跳过与上限 4 个用例（对应 Android MealCombosTest.kt）
 * [POS]: MealCombos.find 的分组、顺序与上限单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import type { MealEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { MealCombos } from './MealCombos'

const rice = mealFoodEntry({ name: '米饭', category: '主食' })
const egg = mealFoodEntry({ name: '鸡蛋', category: '蛋白质' })

function meal(
  id: number,
  type: string,
  minsAgo: number,
  foods: ReturnType<typeof mealFoodEntry>[],
): MealEntity {
  const at = 1_700_000_000_000 - minsAgo * 60_000
  return {
    id,
    eatenAt: at,
    mealType: type,
    imagePath: null,
    itemsJson: MealItemsCodec.encode(foods, ''),
    kcalMid: null,
    proteinG: null,
    fatG: null,
    carbG: null,
    fiberG: null,
    sodiumMg: null,
    source: 'ai',
    createdAt: at,
    updatedAt: at,
  }
}

describe('MealCombosTest', () => {
  test('repeatedSameFoodsInSameMealTypeBecomesCombo', () => {
    const meals = [
      meal(1, '早餐', 10, [rice, egg]),
      meal(2, '早餐', 1_000, [egg, rice]),
      meal(3, '早餐', 2_000, [rice]),
    ]

    const combos = MealCombos.find(meals)

    expect(combos.length).toBe(1)
    expect(combos[0]!.count).toBe(2)
    expect(combos[0]!.mealType).toBe('早餐')
    expect(new Set(combos[0]!.foods.map((it) => it.name))).toEqual(new Set(['米饭', '鸡蛋']))
    // 用最近一餐的食物顺序，以 " + " 连接名称
    expect(combos[0]!.label).toBe('米饭 + 鸡蛋')
  })

  test('sameFoodsInDifferentMealTypeAreNotMerged', () => {
    const meals = [
      meal(1, '早餐', 10, [rice, egg]),
      meal(2, '午餐', 600, [rice, egg]),
    ]

    expect(MealCombos.find(meals)).toEqual([])
  })

  test('singleOccurrenceIsNotACombo', () => {
    const meals = [meal(1, '早餐', 10, [rice, egg])]

    expect(MealCombos.find(meals)).toEqual([])
  })

  test('malformedItemsAreSkippedAndLimitIsRespected', () => {
    const broken: MealEntity = {
      id: 9,
      eatenAt: 1,
      mealType: '早餐',
      imagePath: null,
      itemsJson: '{',
      kcalMid: null,
      proteinG: null,
      fatG: null,
      carbG: null,
      fiberG: null,
      sodiumMg: null,
      source: 'ai',
      createdAt: 1,
      updatedAt: 1,
    }
    const meals = [
      broken,
      meal(1, '早餐', 10, [rice]),
      meal(2, '早餐', 20, [rice]),
      meal(3, '午餐', 30, [egg]),
      meal(4, '午餐', 40, [egg]),
      meal(5, '晚餐', 50, [rice, egg]),
      meal(6, '晚餐', 60, [rice, egg]),
    ]

    const combos = MealCombos.find(meals, 2)

    expect(combos.length).toBe(2)
  })
})
