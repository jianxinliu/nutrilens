/**
 * [INPUT]: 依赖 ./MealDietQuery、./MealItemsCodec、../app/Navigation 的 mealFoodEntry、../data/Entities 的 MealEntity/WaterEntity
 * [OUTPUT]: 无导出；日期窗口解析、区间校验、按日分组文本、多日结构摘要与饮水按天汇总 8 个用例（对应 Android MealDietQueryTest.kt）
 * [POS]: MealDietQuery 的 resolve/formatList/formatDiet/waterMlByDay 单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import type { MealEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { MealDietQuery } from './MealDietQuery'
import type { DietQueryWindow, ResolveResult } from './MealDietQuery'

const zone = 'Asia/Shanghai'

/** Asia/Shanghai 固定 UTC+8，无夏令时。 */
function dayStart(y: number, m: number, d: number): number {
  return Date.UTC(y, m - 1, d) - 8 * 3600_000
}

function meal(
  id: number,
  type: string,
  eatenAt: number,
  ...foods: ReturnType<typeof mealFoodEntry>[]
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

function okWindow(r: ResolveResult): DietQueryWindow {
  if (r.kind !== 'ok') throw new Error(`期望解析成功，实际错误：${r.message}`)
  return r.window
}

function errMessage(r: ResolveResult): string {
  if (r.kind !== 'err') throw new Error('期望解析失败，实际成功')
  return r.message
}

describe('MealDietQueryTest', () => {
  test('resolve_defaultsToToday', () => {
    const now = dayStart(2026, 11, 6) + 12 * 3_600_000
    const w = okWindow(MealDietQuery.resolve(null, null, null, null, now, zone))
    expect(w.dayKeys).toEqual(['2026-11-06'])
    expect(w.label).toBe('2026-11-06')
    expect(w.isSingleDay).toBe(true)
  })

  test('resolve_dateSingleDay', () => {
    const w = okWindow(MealDietQuery.resolve('2026-11-01', null, null, null, Date.now(), zone))
    expect(w.dayKeys).toEqual(['2026-11-01'])
    expect(w.startInclusive).toBe(dayStart(2026, 11, 1))
    expect(w.endExclusive).toBe(dayStart(2026, 11, 2))
  })

  test('resolve_daysIncludesToday', () => {
    const now = dayStart(2026, 11, 6) + 8 * 3_600_000
    const w = okWindow(MealDietQuery.resolve(null, null, null, 7, now, zone))
    expect(w.dayKeys.length).toBe(7)
    expect(w.dayKeys[0]).toBe('2026-10-31')
    expect(w.dayKeys[w.dayKeys.length - 1]).toBe('2026-11-06')
    expect(w.label).toContain('近 7 天')
  })

  test('resolve_fromToPreferOverDate', () => {
    const w = okWindow(
      MealDietQuery.resolve('2026-11-06', '2026-11-01', '2026-11-03', null, Date.now(), zone),
    )
    expect(w.dayKeys).toEqual(['2026-11-01', '2026-11-02', '2026-11-03'])
  })

  test('resolve_rejectsBadRange', () => {
    const missing = errMessage(
      MealDietQuery.resolve(null, '2026-11-01', null, null, Date.now(), zone),
    )
    expect(missing).toContain('成对')
    const inverted = errMessage(
      MealDietQuery.resolve(null, '2026-11-05', '2026-11-01', null, Date.now(), zone),
    )
    expect(inverted).toContain('早于')
    const badDays = errMessage(MealDietQuery.resolve(null, null, null, 0, Date.now(), zone))
    expect(badDays).toContain('1–31')
  })

  test('formatList_groupsByDayWithWater', () => {
    const w = okWindow(
      MealDietQuery.resolve(null, '2026-11-05', '2026-11-06', null, Date.now(), zone),
    )
    const meals = [
      meal(1, '午餐', dayStart(2026, 11, 5) + 12 * 3_600_000, mealFoodEntry({ name: '米饭', category: '主食' })),
      meal(2, '早餐', dayStart(2026, 11, 6) + 8 * 3_600_000, mealFoodEntry({ name: '牛奶', category: '奶类' })),
    ]
    const water = new Map([['2026-11-05', 500]])
    const text = MealDietQuery.formatList(w, meals, water)
    expect(text).toContain('【餐食列表')
    expect(text).toContain('共 2 餐')
    expect(text).toContain('— 2026-11-05 —')
    expect(text).toContain('#1')
    expect(text).toContain('米饭（主食）')
    expect(text).toContain('饮水约 500 ml')
    expect(text).toContain('— 2026-11-06 —')
    expect(text).toContain('牛奶（奶类）')
  })

  test('formatDiet_multiDayIncludesWeekSummary', () => {
    const now = dayStart(2026, 11, 6) + 10 * 3_600_000
    const w = okWindow(MealDietQuery.resolve(null, null, null, 3, now, zone))
    const meals = [
      meal(
        1,
        '午餐',
        dayStart(2026, 11, 5) + 12 * 3_600_000,
        mealFoodEntry({ name: '米饭', category: '主食' }),
        mealFoodEntry({ name: '青菜', category: '蔬菜' }),
        mealFoodEntry({ name: '鸡蛋', category: '蛋白质' }),
      ),
      meal(
        2,
        '晚餐',
        dayStart(2026, 11, 6) + 18 * 3_600_000,
        mealFoodEntry({ name: '面条', category: '主食' }),
        mealFoodEntry({ name: '苹果', category: '水果' }),
      ),
    ]
    const text = MealDietQuery.formatDiet(w, meals)
    expect(text).toContain('【膳食结构')
    expect(text).toContain('有记录')
    expect(text).toContain('分日：')
    expect(text).toContain('2026-11-05')
    expect(text).toContain('2026-11-06')
  })

  test('waterMlByDay_sumsPerDay', () => {
    const entries = [
      { id: 1, at: dayStart(2026, 11, 6) + 9 * 3_600_000, ml: 250 },
      { id: 2, at: dayStart(2026, 11, 6) + 15 * 3_600_000, ml: 300 },
      { id: 3, at: dayStart(2026, 11, 5) + 10 * 3_600_000, ml: 200 },
    ]
    const map = MealDietQuery.waterMlByDay(entries, zone)
    expect(map.get('2026-11-06')).toBe(550)
    expect(map.get('2026-11-05')).toBe(200)
  })
})
