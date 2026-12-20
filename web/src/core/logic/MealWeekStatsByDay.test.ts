import { describe, expect, test } from 'vitest'
import type { MealEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { MealWeekStats } from './MealWeekStats'

const now = 1_700_000_000_000

function meal(id: number, at: number, food = '米饭', category = '主食'): MealEntity {
  return {
    id,
    eatenAt: at,
    mealType: '午餐',
    imagePath: null,
    itemsJson: MealItemsCodec.encode([mealFoodEntry({ name: food, category })], ''),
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

describe('MealWeekStatsByDayTest', () => {
  test('byDayReturnsSevenAscendingDaysWithAggregates', () => {
    const days = MealWeekStats.byDay(
      [
        meal(1, now),
        meal(2, now - 60_000, '青菜', '蔬菜'),
        meal(3, now - 24 * 3_600_000, '鸡蛋', '蛋白质'),
      ],
      now,
    )

    expect(days.length).toBe(7)
    const keys = days.map((it) => it.dateKey)
    expect(keys).toEqual(keys.slice().sort())
    expect(days[days.length - 1]!.mealCount).toBe(2) // 今天
    // 同一天内按 eatenAt 升序，now-60s 的青菜排在 now 的米饭之前
    expect(days[days.length - 1]!.foods.map((it) => it.name)).toEqual(['青菜', '米饭'])
    expect(days[5]!.mealCount).toBe(1) // 昨天
    expect(days.slice(0, 5).every((it) => it.mealCount === 0)).toBe(true)
  })

  test('emptyInputStillReturnsSevenEmptyDays', () => {
    const days = MealWeekStats.byDay([], now)

    expect(days.length).toBe(7)
    expect(days.every((it) => it.mealCount === 0 && it.foods.length === 0)).toBe(true)
  })

  test('dayBoundaryRespectsLocalMidnight', () => {
    const cal = new Date(now)
    cal.setHours(0, 0, 0, 0)
    const midnight = cal.getTime()

    const days = MealWeekStats.byDay(
      [meal(1, midnight + 1), meal(2, midnight - 1, '鸡蛋', '蛋白质')],
      now,
    )

    expect(days[days.length - 1]!.mealCount).toBe(1) // 今天 00:00 之后
    expect(days[5]!.mealCount).toBe(1) // 昨天 23:59:59.999
    expect(days[days.length - 1]!.foods[0]!.name).toBe('米饭')
    expect(days[5]!.foods[0]!.name).toBe('鸡蛋')
  })
})
