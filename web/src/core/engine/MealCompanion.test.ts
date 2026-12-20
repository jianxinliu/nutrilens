import { describe, expect, test } from 'vitest'
import { DietFood, DietMeal, DietQuality, FoodTag } from './DietQuality'
import { FoodNutrition } from './MealLog'
import type { DailyNutritionTarget } from './MealLog'
import { MealCompanion, MealCompanionRecord, PatternTone } from './MealCompanion'

function rec(
  p: Partial<MealCompanionRecord> & {
    dateKey: string
    mealType: string
    eatenAt: number
    foods: DietFood[]
  },
): MealCompanionRecord {
  return {
    context: '',
    satiety: '',
    feelings: new Set<string>(),
    nutrition: null,
    ...p,
  }
}

describe('MealCompanionTest', () => {
  test('parseNetContentHandlesSingleSmallAndMultipack', () => {
    expect(MealCompanion.parseNetContentGrams('净含量：50g')).toBe(50)
    expect(MealCompanion.parseNetContentGrams('250mL')).toBe(250)
    expect(MealCompanion.parseNetContentGrams('30g×6袋')).toBe(30)
    expect(MealCompanion.parseNetContentGrams('6×30g')).toBe(30)
    expect(MealCompanion.parseNetContentGrams('10袋*25克')).toBe(25)
    expect(MealCompanion.parseNetContentGrams('3g')).toBe(3)
    expect(MealCompanion.parseNetContentGrams('5kg')).toBe(5000)
    expect(MealCompanion.parseNetContentGrams('1L')).toBe(1000)
    expect(MealCompanion.parseNetContentGrams('无规格说明')).toBeNull()
  })

  test('computeStreakCountsTodayAndGracefulYesterday', () => {
    const dates = ['2026-11-24', '2026-11-23', '2026-11-22', '2026-11-21', '2026-11-20']
    expect(
      MealCompanion.computeStreak(new Set(['2026-11-24', '2026-11-23', '2026-11-22']), dates),
    ).toBe(3)
    expect(MealCompanion.computeStreak(new Set(['2026-11-23', '2026-11-22']), dates)).toBe(2)
    expect(MealCompanion.computeStreak(new Set(['2026-11-21']), dates)).toBe(0)
  })

  test('suggestNextMealTargetsMissingVegAndProteinAndRespectsLoggedDinner', () => {
    const meal = DietMeal('午餐', 1_700_000_000_000, [DietFood('白米饭', '主食')])
    const report = DietQuality.analyzeDay([meal], 500)
    const target: DailyNutritionTarget = {
      kcal: 1900,
      proteinGrams: 95,
      fatGrams: 60,
      carbsGrams: 240,
      fiberGrams: 25,
      sodiumMg: 2000,
    }
    const consumed = new FoodNutrition(220, 5, 1, 50, 1, 10)
    const noon = new Date(2026, 10, 24, 13, 0, 0).getTime()
    const sug = MealCompanion.suggestNextMeal(
      report,
      consumed,
      target,
      noon,
      null,
      new Set(['午餐']),
    )
    expect(sug).not.toBeNull()
    expect(sug!.mealLabel).toBe('晚餐')
    expect(sug!.example.includes('绿叶菜') || sug!.example.includes('西兰花')).toBe(true)
    expect(sug!.reason.includes('蛋白')).toBe(true)

    // 19:00 已记录晚餐后，不再推荐晚餐，改为明日早餐
    const evening = new Date(2026, 10, 24, 19, 0, 0).getTime()
    const afterDinner = MealCompanion.suggestNextMeal(
      report,
      consumed,
      target,
      evening,
      null,
      new Set(['午餐', '晚餐']),
    )
    expect(afterDinner!.mealLabel).toBe('明日早餐')
  })

  test('analyzePatternsFindsSleepyRefinedCarbsTakeawayAndExcludesUnfinishedToday', () => {
    const records = [
      rec({
        dateKey: '2026-11-21',
        mealType: '午餐',
        eatenAt: 1,
        foods: [DietFood('白米饭', '主食'), DietFood('炸鸡排', '蛋白质', new Set([FoodTag.FRIED]))],
        context: '外卖',
        satiety: '偏饱',
        feelings: new Set(['犯困']),
        nutrition: new FoodNutrition(1850, 92, 60, 220, 18, 1400),
      }),
      rec({
        dateKey: '2026-11-22',
        mealType: '午餐',
        eatenAt: 2,
        foods: [DietFood('红烧牛肉面', '主食', new Set([FoodTag.REFINED_GRAIN]))],
        context: '外卖',
        satiety: '撑了',
        feelings: new Set(['犯困']),
        nutrition: new FoodNutrition(1900, 95, 58, 230, 20, 1600),
      }),
      rec({
        dateKey: '2026-11-23',
        mealType: '晚餐',
        eatenAt: 3,
        foods: [DietFood('炒饭', '主食')],
        context: '外卖',
        satiety: '刚好',
        feelings: new Set<string>(),
        nutrition: new FoodNutrition(1880, 90, 55, 240, 18, 1100),
      }),
      // 今天上午刚记了 1 个鸡蛋，尚未过完，不应拉低均值触发蛋白偏低
      rec({
        dateKey: '2026-11-24',
        mealType: '早餐',
        eatenAt: 4,
        foods: [DietFood('鸡蛋', '蛋白质')],
        nutrition: new FoodNutrition(80, 7, 5, 1, 0, 80),
      }),
    ]
    const target: DailyNutritionTarget = {
      kcal: 1900,
      proteinGrams: 95,
      fatGrams: 60,
      carbsGrams: 240,
      fiberGrams: 25,
      sodiumMg: 2000,
    }
    const morning = new Date(2026, 10, 24, 9, 0, 0).getTime()

    const patterns = MealCompanion.analyzePatterns(records, target, '2026-11-24', morning)
    expect(patterns.some((it) => it.id === 'sleepy_pattern')).toBe(true)
    expect(patterns.some((it) => it.id === 'takeaway_pattern')).toBe(true)
    expect(patterns.some((it) => it.id === 'satiety_pattern')).toBe(true)
    const macro = patterns.find((it) => it.id === 'macro_trend')
    expect(macro).toBeDefined()
    expect(macro!.tone).toBe(PatternTone.GOOD)
    expect(macro!.detail).toContain('近 3 个完整日')
  })

  test('gutPatternDeduplicatesFoodWithinSameMealAndSatietyHandlesTies', () => {
    const records = [
      rec({
        dateKey: '2026-11-21',
        mealType: '早餐',
        eatenAt: 1,
        foods: [DietFood('牛奶', '奶类'), DietFood('牛奶', '奶类')],
        satiety: '撑了',
        feelings: new Set(['胀气']),
      }),
      rec({
        dateKey: '2026-11-22',
        mealType: '晚餐',
        eatenAt: 2,
        foods: [DietFood('豆浆', '蛋白质')],
        satiety: '偏饱',
        feelings: new Set(['胀气']),
      }),
    ]
    const patterns = MealCompanion.analyzePatterns(records)
    const gut = patterns.find((it) => it.id === 'gut_pattern')!
    // 牛奶虽在同一餐出现两次，但只算 1 餐，不应被当成跨餐重复食材
    expect(gut.detail.includes('牛奶')).toBe(false)
    const satiety = patterns.find((it) => it.id === 'satiety_pattern')!
    // 早餐 1 次、晚餐 1 次平票，不应硬点名某单一餐次
    expect(satiety.title).toBe('近期容易吃撑')
  })

  test('positiveFeelingPatternTitleDoesNotReadAsHighCalorie', () => {
    const records = [1, 2].map((day) =>
      rec({
        dateKey: `2026-11-2${day}`,
        mealType: '午餐',
        eatenAt: 1_700_000_000_000 + day,
        foods: [DietFood('西兰花', '蔬菜'), DietFood('鸡蛋', '蛋白质')],
        feelings: new Set(['精力好']),
      }),
    )
    const pattern = MealCompanion.analyzePatterns(records).find(
      (it) => it.id === 'positive_feeling',
    )!
    expect(pattern.title).toBe('吃完状态好的搭配')
  })
})
