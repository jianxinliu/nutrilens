/**
 * [INPUT]: 依赖 ./MealDigest、./MealItemsCodec、../app/Navigation 的 mealFoodEntry、../data/Entities 的 MealEntity
 * [OUTPUT]: 无导出；当天饮食摘要文本 4 个用例（对应 Android MealDigestTest.kt）
 * [POS]: MealDigest 的空输入、食物/分类/餐次、当天未过完时刻与时间排序单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import type { MealEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { MealDigest } from './MealDigest'

function at(hour: number, minute = 0): number {
  const d = new Date()
  d.setHours(hour, minute, 0, 0)
  return d.getTime()
}

function meal(
  id: number,
  type: string,
  eatenAt: number,
  foods: ReturnType<typeof mealFoodEntry>[],
): MealEntity {
  return {
    id,
    eatenAt,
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
    createdAt: eatenAt,
    updatedAt: eatenAt,
  }
}

describe('MealDigestTest', () => {
  test('emptyMealsAndNoWaterProduceBlank', () => {
    expect(MealDigest.digest([])).toBe('')
  })

  test('includesFoodNamesCategoriesAndMealType', () => {
    const text = MealDigest.digest([
      meal(1, '午餐', 1_700_000_000_000, [
        mealFoodEntry({ name: '米饭', category: '主食' }),
        mealFoodEntry({ name: '番茄炒蛋', category: '蛋白质' }),
      ]),
    ])

    expect(text).toContain('今日已记录 1 餐')
    expect(text).toContain('午餐')
    expect(text).toContain('米饭')
    expect(text).toContain('番茄炒蛋')
    expect(text).toContain('涉及分类：')
    expect(text).toContain('主食')
    expect(text).toContain('蛋白质')
  })

  test('partialDayDigestCarriesCurrentTimeAndSkipsFutureMealWarnings', () => {
    const now = at(12, 30)
    const text = MealDigest.digest(
      [meal(1, '早餐', at(7, 30), [mealFoodEntry({ name: '牛奶', category: '奶饮' })])],
      0,
      new Set(),
      now,
    )

    expect(text).toContain('现在是午餐时段，今天还没过完')
    // 午餐、晚餐还没到时间，不应因为「三餐不齐」进入需注意。
    expect(text).not.toContain('需注意：规律进餐')
  })

  test('multipleMealsAreListedInTimeOrder', () => {
    const breakfast = meal(1, '早餐', 1_700_000_000_000, [mealFoodEntry({ name: '牛奶', category: '奶类' })])
    const lunch = meal(2, '午餐', 1_700_003_600_000, [mealFoodEntry({ name: '米饭', category: '主食' })])

    const text = MealDigest.digest([lunch, breakfast])

    expect(text).toContain('今日已记录 2 餐')
    expect(text).toContain('早餐')
    expect(text).toContain('午餐')
    // 早餐时间更早，应排在午餐之前
    expect(text.indexOf('早餐')).toBeLessThan(text.indexOf('午餐'))
  })
})
