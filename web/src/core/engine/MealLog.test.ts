import { describe, expect, test } from 'vitest'
import {
  ActivityLevel,
  DailyNutritionTargets,
  FoodNutrition,
  MealFood,
  MealLog,
  MealProfileExtractor,
  NutritionGoal,
  PORTION_TIER_FACTOR,
  PortionTier,
  ProfileSex
} from './MealLog'
import { MealFoodsData } from './MealFoodsData'

describe('MealLog', () => {
  test('explicit grams override portion tier', () => {
    const food = MealLog.foods[0]
    const withGrams = MealLog.nutritionFor(food, PortionTier.LARGE, 5.0)
    const expected = food.per100g.times(0.05)
    expect(Math.abs(withGrams.kcal - expected.kcal)).toBeLessThanOrEqual(0.001)
    const total = MealLog.total([{ foodId: food.id, portion: PortionTier.LARGE, grams: 5.0 }])
    expect(Math.abs(total.nutrition.kcal - expected.kcal)).toBeLessThanOrEqual(0.001)
  })

  test('portion tiers scale all nutrients by serving grams', () => {
    const food = MealLog.resolveFood('rice_cooked')!
    const small = MealLog.nutritionFor(food, PortionTier.SMALL)
    const medium = MealLog.nutritionFor(food, PortionTier.MEDIUM)
    const large = MealLog.nutritionFor(food, PortionTier.LARGE)
    expect(PORTION_TIER_FACTOR[PortionTier.SMALL]).toBe(0.6)
    expect(PORTION_TIER_FACTOR[PortionTier.MEDIUM]).toBe(1.0)
    expect(PORTION_TIER_FACTOR[PortionTier.LARGE]).toBe(1.5)
    expect(Math.abs(small.kcal - (food.per100g.kcal * food.baseGrams / 100.0) * 0.6)).toBeLessThanOrEqual(1e-9)
    expect(Math.abs(large.kcal - medium.kcal * 1.5)).toBeLessThanOrEqual(1e-9)
    expect(Math.abs(large.sodium - medium.sodium * 1.5)).toBeLessThanOrEqual(1e-9)
  })

  test('match names aliases and ignore punctuation whitespace and case', () => {
    expect(MealLog.matchFoods('西红柿')[0].food.name).toBe('番茄')
    expect(MealLog.matchFoods(' 米 饭！')[0].food.name).toBe('米饭')
    expect(MealLog.matchFoods('燕麦')[0].food.name).toBe('燕麦片')
    expect(MealLog.matchFoods('不存在的食物')).toEqual([])
    expect(MealLog.matchFoods('米饭', 0)).toEqual([])
  })

  test('resolution and totals report unknown ids without counting them', () => {
    expect(MealLog.resolveFood('missing')).toBeNull()
    const result = MealLog.total([
      { foodId: 'rice_cooked' },
      { foodId: 'banana', portion: PortionTier.SMALL },
      { foodId: 'missing' }
    ])
    expect(result.itemCount).toBe(2)
    expect(result.unknownFoodIds).toEqual(['missing'])
    const rice = MealLog.nutritionFor(MealLog.resolveFood('rice_cooked')!, PortionTier.MEDIUM)
    const banana = MealLog.nutritionFor(MealLog.resolveFood('banana')!, PortionTier.SMALL)
    expect(Math.abs(result.nutrition.kcal - (rice.kcal + banana.kcal))).toBeLessThanOrEqual(1e-9)
    expect(MealLog.total([]).nutrition).toEqual(FoodNutrition.ZERO)
  })

  test('nutrition rejects negative and non-finite values', () => {
    expect(() => new FoodNutrition(-1.0, 0.0, 0.0, 0.0, 0.0, 0.0)).toThrow()
    expect(() => new FoodNutrition(1.0, 0.0, 0.0, 0.0, 0.0, Number.NaN)).toThrow()
    expect(() => FoodNutrition.ZERO.times(Number.POSITIVE_INFINITY)).toThrow()
  })

  test('curated catalog has about 150 unique foods and complete nutrition', () => {
    const foods = MealFoodsData.foods
    // 目录会持续扩充，这里只保证规模下限与唯一性，不锁死具体条数。
    expect(foods.length).toBeGreaterThanOrEqual(140)
    expect(new Set(foods.map((food) => food.id)).size).toBe(foods.length)
    expect(foods.every((food) => food.baseGrams > 0 && food.per100g.kcal >= 0)).toBe(true)
  })
})

describe('MealProfile', () => {
  const emptyProfile = {
    ageYears: null,
    sex: null,
    heightCm: null,
    weightKg: null,
    activityLevel: null,
    goal: null
  }

  test('extracts profile facts from Chinese text', () => {
    expect(MealProfileExtractor.extract('男，35岁，身高175cm，体重78kg，每周运动，想减脂')).toEqual({
      ageYears: 35,
      sex: ProfileSex.MALE,
      heightCm: 175.0,
      weightKg: 78.0,
      activityLevel: ActivityLevel.MODERATE,
      goal: NutritionGoal.LOSE_WEIGHT
    })
  })

  test('partial or implausible profile facts are not invented', () => {
    expect(MealProfileExtractor.extract('我最近想控制饮食，但没有提供个人数据')).toEqual(emptyProfile)
    expect(MealProfileExtractor.extract('年龄 150 岁，身高 90cm，体重 500kg')).toEqual(emptyProfile)
    expect(
      DailyNutritionTargets.calculate({ ...emptyProfile, ageYears: 35, sex: ProfileSex.FEMALE })
    ).toBeNull()
    expect(
      DailyNutritionTargets.calculate({
        ...emptyProfile,
        ageYears: 17,
        sex: ProfileSex.FEMALE,
        heightCm: 160.0,
        weightKg: 55.0
      })
    ).toBeNull()
  })

  test('target uses profile and goal and defaults activity to sedentary', () => {
    const base = {
      ageYears: 30,
      sex: ProfileSex.FEMALE,
      heightCm: 165.0,
      weightKg: 60.0,
      activityLevel: null,
      goal: null
    }
    const maintain = DailyNutritionTargets.calculate(base)!
    const active = DailyNutritionTargets.calculate({ ...base, activityLevel: ActivityLevel.MODERATE })!
    const lose = DailyNutritionTargets.calculate({ ...base, goal: NutritionGoal.LOSE_WEIGHT })!
    const gain = DailyNutritionTargets.calculate({ ...base, goal: NutritionGoal.GAIN_WEIGHT })!
    expect(active.kcal).toBeGreaterThan(maintain.kcal)
    expect(Math.abs(lose.kcal - maintain.kcal * 0.85)).toBeLessThanOrEqual(1e-9)
    expect(Math.abs(gain.kcal - maintain.kcal * 1.10)).toBeLessThanOrEqual(1e-9)
    expect(
      Math.abs(
        maintain.kcal - (maintain.proteinGrams * 4 + maintain.fatGrams * 9 + maintain.carbsGrams * 4)
      )
    ).toBeLessThanOrEqual(1e-8)
    expect(maintain.fiberGrams).toBe(25.0)
    expect(maintain.sodiumMg).toBe(2000.0)
  })

  test('targets never return below safety floor and text convenience needs complete data', () => {
    const smallProfile = {
      ageYears: 120,
      sex: ProfileSex.FEMALE,
      heightCm: 100.0,
      weightKg: 25.0,
      activityLevel: ActivityLevel.SEDENTARY,
      goal: NutritionGoal.LOSE_WEIGHT
    }
    expect(DailyNutritionTargets.calculate(smallProfile)!.kcal).toBeGreaterThanOrEqual(1200.0)
    expect(DailyNutritionTargets.fromText('女，35岁，减脂')).toBeNull()
    expect(DailyNutritionTargets.fromText('女性，35岁，身高165cm，体重60kg，久坐，维持体重')).not.toBeNull()
  })

  test('total accepts foods outside the bundled catalog', () => {
    const custom = new MealFood(
      'ai_x1',
      '测试补充食物',
      [],
      '其他',
      200.0,
      new FoodNutrition(150.0, 5.0, 3.0, 28.0, 1.0, 200.0)
    )
    const total = MealLog.total(
      [{ foodId: 'ai_x1', portion: PortionTier.MEDIUM }],
      [...MealLog.foods, custom]
    )
    expect(total.unknownFoodIds).toEqual([])
    expect(Math.abs(total.nutrition.kcal - 300.0)).toBeLessThanOrEqual(0.001)
    expect(total.itemCount).toBe(1)
  })
})
