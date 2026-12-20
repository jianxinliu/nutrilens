/**
 * [INPUT]: 依赖 ./MealFrequentFoods、./MealItemsCodec、../app/Navigation 的 mealFoodEntry
 * [OUTPUT]: 无导出；按频次排序、跨餐累计与上限、空历史 3 个用例（对应 Android MealFrequentFoodsTest.kt）
 * [POS]: MealFrequentFoods 常吃食物统计单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { MealFrequentFoods } from './MealFrequentFoods'

function jsonOf(...foods: ReturnType<typeof mealFoodEntry>[]): string {
  return MealItemsCodec.encode(foods, '')
}

describe('MealFrequentFoodsTest', () => {
  test('ordersByFrequency', () => {
    const jsons = [
      jsonOf(mealFoodEntry({ name: '米饭', category: '主食' })),
      jsonOf(mealFoodEntry({ name: '米饭', category: '主食' })),
      jsonOf(mealFoodEntry({ name: '鸡蛋', category: '蛋白质' })),
    ]

    const top = MealFrequentFoods.top(jsons)

    expect(top[0]!.name).toBe('米饭')
    expect(top.length).toBe(2)
    expect(top.map((it) => it.name)).toContain('鸡蛋')
  })

  test('countsAcrossFoodsAndRespectsLimitSkippingMalformed', () => {
    const jsons = [
      jsonOf(
        mealFoodEntry({ name: '米饭', category: '主食' }),
        mealFoodEntry({ name: '鸡蛋', category: '蛋白质' }),
      ),
      jsonOf(mealFoodEntry({ name: '青菜', category: '蔬菜' })),
    ]

    const top = MealFrequentFoods.top([...jsons, 'not-json'], 2)

    expect(top.length).toBe(2)
  })

  test('emptyHistoryYieldsEmpty', () => {
    expect(MealFrequentFoods.top([])).toEqual([])
  })
})
