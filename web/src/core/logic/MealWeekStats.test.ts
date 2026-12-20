import { describe, expect, test } from 'vitest'
import type { MealEntity, WaterEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import type { MealFoodEntry } from '../app/Navigation'
import { DietQuality, DietStatus } from '../engine/DietQuality'
import { MealItemsCodec } from './MealItemsCodec'
import { MealWeekStats, MealWeekTone } from './MealWeekStats'
import type { DayDetail } from './MealWeekStats'

function nowNoon(): number {
  const d = new Date()
  d.setHours(12, 0, 0, 0)
  return d.getTime()
}

function at(now: number, daysAgo: number, hour = 12): number {
  const d = new Date(now)
  d.setDate(d.getDate() - daysAgo)
  d.setHours(hour, 0, 0, 0)
  return d.getTime()
}

function meal(
  id: number,
  eatenAt: number,
  foods: MealFoodEntry[],
  type = '午餐',
  kcal: number | null = null,
  protein: number | null = null,
): MealEntity {
  return {
    id,
    eatenAt,
    mealType: type,
    imagePath: null,
    itemsJson: MealItemsCodec.encode(foods, ''),
    kcalMid: kcal,
    proteinG: protein,
    fatG: null,
    carbG: null,
    fiberG: null,
    sodiumMg: null,
    source: 'ai',
    createdAt: eatenAt,
    updatedAt: eatenAt,
  }
}

function todayAt(hour: number): number {
  const d = new Date()
  d.setHours(hour, 0, 0, 0)
  return d.getTime()
}

function food(name: string, category: string): MealFoodEntry {
  return mealFoodEntry({ name, category })
}

function twoMainMeals(firstId: number, now: number, daysAgo: number): MealEntity[] {
  return [
    meal(firstId, at(now, daysAgo, 8), [food('燕麦', '主食')], '早餐'),
    meal(firstId + 1, at(now, daysAgo, 12), [food('米饭', '主食')], '午餐'),
  ]
}

function waterOf(day: DayDetail) {
  return day.report.dimensions.find((it) => it.id === DietQuality.ID_WATER)
}

describe('MealWeekStatsTest', () => {
  test('byDayReturnsSevenDaysIncludingTodayAscending', () => {
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 0), [food('米饭', '主食')]),
      meal(2, at(now, 0), [food('青菜', '蔬菜')]),
      meal(3, at(now, 6), [food('鸡蛋', '蛋白质')]),
    ]

    const days = MealWeekStats.byDay(meals, now)

    expect(days.length).toBe(7)
    const keys = days.map((it) => it.dateKey)
    expect(keys).toEqual(keys.slice().sort())
    expect(days[days.length - 1]!.mealCount).toBe(2) // 今天
    expect(days[days.length - 1]!.foods.map((it) => it.name)).toEqual(['米饭', '青菜'])
    expect(days[0]!.mealCount).toBe(1) // 6 天前
    expect(days[0]!.foods[0]!.name).toBe('鸡蛋')
    expect(days.slice(1, 6).every((it) => it.mealCount === 0)).toBe(true)
  })

  test('insightsWithNoRecordsIsInfo', () => {
    const insights = MealWeekStats.insights(MealWeekStats.byDay([], nowNoon()))

    expect(insights.length).toBe(1)
    expect(insights[0]!.tone).toBe(MealWeekTone.INFO)
  })

  test('missingVegetableAndProteinWarnWhenThreeOrMoreDays', () => {
    const now = nowNoon()
    // 过去的日子要记满两顿正餐才算完整，否则缺蔬菜、缺蛋白不计入。
    const meals = [0, 1, 2].flatMap((d) => [
      meal(d * 2 + 1, at(now, d, 8), [food('米饭', '主食')], '早餐'),
      meal(d * 2 + 2, at(now, d), [food('米饭', '主食')]),
    ])

    const insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

    expect(insights.some((it) => it.tone === MealWeekTone.WARN && it.text.includes('蔬菜'))).toBe(true)
    expect(insights.some((it) => it.tone === MealWeekTone.WARN && it.text.includes('蛋白'))).toBe(true)
  })

  test('balancedWeekHasNoVegOrProteinWarning', () => {
    const now = nowNoon()
    const meals = [0, 1, 2].map((d) =>
      meal(d + 1, at(now, d), [
        food('米饭', '主食'),
        food('青菜', '蔬菜'),
        food('鸡蛋', '蛋白质'),
        food('清蒸鱼', '蛋白质'),
      ]),
    )

    const insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

    expect(insights.some((it) => it.text.includes('没吃到蔬菜'))).toBe(false)
    expect(insights.some((it) => it.text.includes('蛋白来源不足'))).toBe(false)
  })

  test('fewRecordedDaysGiveInfoCountHint', () => {
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 0), [food('米饭', '主食'), food('青菜', '蔬菜'), food('鸡蛋', '蛋白质')]),
    ]

    const insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

    expect(insights.some((it) => it.tone === MealWeekTone.INFO && it.text.includes('只记录了 1 天'))).toBe(true)
  })

  test('weekReportDedupsFoodKindsAcrossDays', () => {
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 0), [food('米饭', '主食'), food('青菜', '蔬菜')]),
      meal(2, at(now, 1), [food('米饭', '主食'), food('苹果', '水果')]),
    ]
    const report = MealWeekStats.weekReport(MealWeekStats.byDay(meals, now))
    expect(report.recordedDays).toBe(2)
    expect(report.totalFoodKinds).toBe(3)
    expect(report.summary.trim() !== '').toBe(true)
  })

  test('incompletePastDaysAreLeftOutOfStructureInsights', () => {
    const now = nowNoon()
    const meals = [1, 2, 3].map((d) => meal(d, at(now, d), [food('米饭', '主食')]))

    const insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

    expect(insights.some((it) => it.text.includes('3 天记录不全'))).toBe(true)
    expect(insights.some((it) => it.text.includes('没吃到蔬菜'))).toBe(false)
    expect(insights.some((it) => it.text.includes('蛋白来源不足'))).toBe(false)
  })

  test('dailyAverageCountsOnlyCompleteDays', () => {
    // 完整一天 1693 kcal，只记了早餐的一天 554 kcal：两天一起平均是 (1693+554)/2=1124，日均应只按完整的那天算。
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 2, 8), [food('燕麦', '主食')], '早餐', 400.0, 15.0),
      meal(2, at(now, 2, 12), [food('米饭', '主食')], '午餐', 700.0, 30.0),
      meal(3, at(now, 2, 19), [food('面条', '主食')], '晚餐', 593.0, 25.0),
      meal(4, at(now, 1, 8), [food('包子', '主食')], '早餐', 554.0, 12.0),
      // 今天中午才吃了两顿，还没过完，也不计入。
      meal(5, at(now, 0, 8), [food('鸡蛋', '蛋白质')], '早餐', 300.0, 20.0),
      meal(6, at(now, 0, 11), [food('米饭', '主食')], '午餐', 500.0, 20.0),
    ]

    const intake = MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now))!

    expect(intake.avgKcal).toBe(1693)
    expect(intake.avgProtein).toBe(70)
    expect(intake.completeDays).toBe(1)
  })

  test('dailyAverageIsNullWhenNoCompleteDay', () => {
    const now = nowNoon()
    const meals = [meal(1, at(now, 1, 8), [food('包子', '主食')], '早餐', 554.0, 12.0)]

    const intake = MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now))!

    expect(intake.avgKcal).toBeNull()
    expect(intake.avgProtein).toBeNull()
    expect(intake.completeDays).toBe(0)
  })

  test('weekIntakeIsNullWithoutAnyEstimate', () => {
    const now = nowNoon()
    const meals = [meal(1, at(now, 1), [food('米饭', '主食')])]
    expect(MealWeekStats.weekIntake(MealWeekStats.byDay(meals, now))).toBeNull()
  })

  test('todayCountsAsCompleteOnlyAfterAllMealTimesPassed', () => {
    const meals = [
      meal(1, todayAt(8), [food('鸡蛋', '蛋白质')], '早餐', 300.0, 20.0),
      meal(2, todayAt(12), [food('米饭', '主食')], '午餐', 600.0, 20.0),
    ]
    expect(MealWeekStats.byDay(meals, todayAt(15)).at(-1)!.completeRecord).toBe(false)
    const evening = MealWeekStats.byDay(meals, todayAt(22))
    expect(evening.at(-1)!.completeRecord).toBe(true)
    expect(MealWeekStats.weekIntake(evening)!.avgKcal).toBe(900)
  })

  test('waterIsCountedOnTheDayItWasLogged', () => {
    const now = nowNoon()
    const meals = [...twoMainMeals(1, now, 1), ...twoMainMeals(3, now, 2)]
    const waters: WaterEntity[] = [
      { id: 1, at: at(now, 1, 9), ml: 800 },
      { id: 2, at: at(now, 1, 15), ml: 800 },
      { id: 3, at: at(now, 3, 9), ml: 500 },
    ]

    const days = MealWeekStats.byDay(meals, now, undefined, 7, waters)

    expect(waterOf(days[5]!)!.status).toBe(DietStatus.GOOD)
    expect(waterOf(days[5]!)!.detail).toBe('这天饮水约 1600 ml。')
    expect(waterOf(days[4]!)!.detail).toBe('这天没有饮水记录。')
    // 只记了水、没记餐的一天仍按没有记录处理。
    expect(days[3]!.mealCount).toBe(0)
    expect(days[3]!.report.dimensions.some((it) => it.id === DietQuality.ID_WATER)).toBe(false)
  })

  test('withoutWaterEntriesEveryDayHasNoWaterRecord', () => {
    const now = nowNoon()
    const days = MealWeekStats.byDay(twoMainMeals(1, now, 1), now)
    expect(waterOf(days[5]!)!.status).toBe(DietStatus.INFO)
    expect(waterOf(days[5]!)!.detail).toBe('这天没有饮水记录。')
  })

  test('fewLoggedCupsOnAPastDayAreNotJudgedAsAShortfall', () => {
    const now = nowNoon()
    const meals = [
      ...twoMainMeals(1, now, 1),
      meal(3, at(now, 2, 8), [food('包子', '主食')], '早餐'),
    ]
    const waters: WaterEntity[] = [
      { id: 1, at: at(now, 1, 9), ml: 300 },
      { id: 2, at: at(now, 2, 9), ml: 300 },
    ]

    const days = MealWeekStats.byDay(meals, now, undefined, 7, waters)

    // 记全的一天和记录不全的一天都一样：水记得少多半是没记全，不判「需补」。
    expect(waterOf(days[5]!)!.status).toBe(DietStatus.INFO)
    expect(waterOf(days[5]!)!.detail).toBe('这天只记了约 300 ml 饮水，可能没记全。')
    expect(waterOf(days[4]!)!.status).toBe(DietStatus.INFO)
  })

  test('weekReportReportsIncompleteDays', () => {
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 1, 8), [food('包子', '主食')], '早餐'),
      meal(2, at(now, 2, 8), [food('燕麦', '主食')], '早餐'),
      meal(3, at(now, 2, 12), [food('米饭', '主食')], '午餐'),
    ]
    const report = MealWeekStats.weekReport(MealWeekStats.byDay(meals, now))
    expect(report.recordedDays).toBe(2)
    expect(report.incompleteDays).toBe(1)
  })

  test('consecutiveEmptyDaysCollapseIntoOneSegment', () => {
    const now = nowNoon()
    const meals = [
      meal(1, at(now, 5), [food('米饭', '主食')]),
      meal(2, at(now, 1), [food('米饭', '主食')]),
    ]
    const days = MealWeekStats.byDay(meals, now)

    const segments = MealWeekStats.daySegments(days)

    // 6 天前空 → 5 天前有 → 4~2 天前空 → 昨天有 → 今天空
    expect(segments.length).toBe(5)
    expect(segments[0]!.kind).toBe('empty')
    expect(segments[1]!.kind).toBe('recorded')
    const gap = segments[2]!
    if (gap.kind !== 'empty') throw new Error('第 3 段应为未记录段')
    expect(gap.days.length).toBe(3)
    expect(gap.label).toBe(`${days[2]!.label}–${days[4]!.label}`)
    expect(segments[3]!.kind).toBe('recorded')
    const tail = segments[4]!
    if (tail.kind !== 'empty') throw new Error('第 5 段应为未记录段')
    expect(tail.label).toBe(days[6]!.label)
  })

  test('foldedGoodLabelDependsOnWhetherOthersAreShown', () => {
    expect(MealWeekStats.foldedGoodLabel(6, 4)).toBe('另有 4 项良好')
    expect(MealWeekStats.foldedGoodLabel(0, 10)).toBe('10 项都良好')
  })
})
