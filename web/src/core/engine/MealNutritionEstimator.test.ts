import { describe, expect, test } from 'vitest'
import { FoodNutrition } from './MealLog'
import { MealNutritionEstimator, NutritionSource } from './MealNutritionEstimator'

describe('MealNutritionEstimator', () => {
  test('packaged exact uses exact per100g and tight range', () => {
    const per100 = new FoodNutrition(400.0, 10.0, 20.0, 45.0, 3.0, 300.0)
    const est = MealNutritionEstimator.estimateItem(
      '全麦燕麦饼干',
      '零食甜点',
      50.0,
      new Set<string>(),
      null,
      null,
      per100
    )

    expect(est.source).toBe(NutritionSource.PACKAGED_EXACT)
    expect(est.nutrition.kcal).toBe(200.0)
    expect(est.nutrition.protein).toBe(5.0)
    expect(est.nutrition.fat).toBe(10.0)
    expect(est.kcalMin).toBe(190.0)
    expect(est.kcalMax).toBe(210.0)
  })

  test('local table matches and applies cooking adjustment for raw ingredient only', () => {
    const raw = MealNutritionEstimator.estimateItem(
      '西兰花',
      '蔬菜',
      150.0,
      new Set<string>(),
      'steamed'
    )
    const rawStirFry = MealNutritionEstimator.estimateItem(
      '西兰花',
      '蔬菜',
      150.0,
      new Set<string>(),
      'stir_fry'
    )
    expect(rawStirFry.source).toBe(NutritionSource.LOCAL_TABLE_CALIBRATED)
    expect(rawStirFry.nutrition.fat).toBeGreaterThan(raw.nutrition.fat + 3.0)
    expect(rawStirFry.nutrition.kcal).toBeGreaterThan(raw.nutrition.kcal + 30.0)
    expect(rawStirFry.nutrition.sodium).toBeGreaterThan(raw.nutrition.sodium + 200.0)

    // 本地库中已是成品菜（清炒西兰花、番茄炒蛋）不得二次叠加油盐
    const dishSteamed = MealNutritionEstimator.estimateItem(
      '清炒西兰花',
      '蔬菜',
      150.0,
      new Set<string>(),
      'steamed'
    )
    const dishStirFry = MealNutritionEstimator.estimateItem(
      '清炒西兰花',
      '蔬菜',
      150.0,
      new Set<string>(),
      'stir_fry'
    )
    expect(dishSteamed.nutrition.kcal).toBe(dishStirFry.nutrition.kcal)
    expect(dishSteamed.nutrition.fat).toBe(dishStirFry.nutrition.fat)
    expect(dishSteamed.nutrition.sodium).toBe(dishStirFry.nutrition.sodium)
    expect(dishStirFry.note.includes('油盐')).toBe(false)
  })

  test('prevents false positive local matches for short and derived foods', () => {
    // 凤梨酥不能误配为「梨」（57 kcal/100g）
    const pastry = MealNutritionEstimator.estimateItem('凤梨酥', '零食甜点', 50.0)
    expect(pastry.note.includes('「梨」')).toBe(false)
    expect(pastry.nutrition.kcal).toBeGreaterThanOrEqual(120.0)

    // 黄豆芽不能误配为干「黄豆」（390 kcal/100g）
    const sprout = MealNutritionEstimator.estimateItem('黄豆芽', '蔬菜', 150.0)
    expect(sprout.note.includes('「黄豆」')).toBe(false)
    expect(sprout.nutrition.kcal).toBeLessThan(120.0)

    // 虾条不能误配为鲜「虾」
    const snack = MealNutritionEstimator.estimateItem('虾条', '零食甜点', 40.0)
    expect(snack.note.includes('「虾」')).toBe(false)

    // 玉米油不能误配为「玉米」
    const oil = MealNutritionEstimator.estimateItem('玉米油', '其他', 10.0)
    expect(oil.note.includes('「玉米」')).toBe(false)

    // 剥离烹饪前缀后仍能精准匹配原料：白灼虾 -> 虾
    const shrimp = MealNutritionEstimator.estimateItem('白灼虾', '蛋白质', 100.0)
    expect(shrimp.note.includes('「虾」')).toBe(true)
  })

  test('notes are short plain sentences with grams', () => {
    const local = MealNutritionEstimator.estimateItem(
      '洋葱',
      '蔬菜',
      80.0,
      new Set<string>(),
      'stir_fry'
    )
    expect(local.note).toBe('参考「洋葱」估算，约 80g，已算上烹调油盐')
    const ai = MealNutritionEstimator.estimateItem(
      '秘制风味手打拼盘',
      '蛋白质',
      120.0,
      new Set<string>(),
      null,
      new FoodNutrition(200.0, 10.0, 8.0, 20.0, 2.0, 100.0)
    )
    expect(ai.note).toBe('AI 估算，约 120g')
    const fallback = MealNutritionEstimator.estimateItem('秘制风味手打拼盘', '蛋白质', 120.0)
    expect(fallback.note).toBe('按常见分量估算，约 120g')
    const drink = MealNutritionEstimator.estimateItem('冰美式', '其他', 350.0)
    expect(drink.note).toBe('无糖/低卡饮品，估算约 350ml')
  })

  test('zero cal drinks do not fall back to high kcal default', () => {
    const tea = MealNutritionEstimator.estimateItem('东方树叶乌龙茶', '其他', 500.0)
    expect(tea.nutrition.kcal).toBeLessThanOrEqual(10.0)
    const coffee = MealNutritionEstimator.estimateItem('冰美式', '其他', 350.0)
    expect(coffee.nutrition.kcal).toBeLessThanOrEqual(15.0)
  })

  test('outlier ai estimate is pulled back toward local table', () => {
    const wildAi = new FoodNutrition(1200.0, 5.0, 50.0, 180.0, 1.0, 50.0)
    const est = MealNutritionEstimator.estimateItem(
      '米饭',
      '主食',
      150.0,
      new Set<string>(),
      'steamed',
      wildAi
    )
    expect(est.source).toBe(NutritionSource.LOCAL_TABLE_CALIBRATED)
    expect(est.nutrition.kcal).toBeLessThan(400.0)
  })

  test('macro consistency fixes conflicting ai kcal', () => {
    const broken = new FoodNutrition(700.0, 20.0, 10.0, 30.0, 4.0, 300.0)
    const est = MealNutritionEstimator.estimateItem(
      '秘制风味手打拼盘',
      '蛋白质',
      180.0,
      new Set<string>(),
      null,
      broken
    )
    expect(est.source).toBe(NutritionSource.AI_ESTIMATED)
    expect(est.nutrition.kcal).toBe(290.0)
  })

  test('scale nutrition maintains ratio and guards non finite', () => {
    const base = new FoodNutrition(200.0, 10.0, 8.0, 22.0, 2.0, 300.0)
    const scaled = MealNutritionEstimator.scaleNutrition(base, 100.0, 150.0)
    expect(scaled.kcal).toBe(300.0)
    expect(scaled.protein).toBe(15.0)
    expect(scaled.fat).toBe(12.0)
    expect(scaled.carbs).toBe(33.0)
    expect(scaled.sodium).toBe(450.0)

    // 1g 相对常见一份不能被 1/20 的比例下限抬回去。
    const oneGram = MealNutritionEstimator.scaleNutrition(base, 200.0, 1.0)
    expect(oneGram.kcal).toBe(1.0)

    // NaN / Infinity 不会抛出 IllegalArgumentException
    expect(MealNutritionEstimator.scaleNutrition(base, Number.NaN, 150.0)).toEqual(base)
    expect(
      MealNutritionEstimator.scaleNutrition(base, 100.0, Number.POSITIVE_INFINITY)
    ).toEqual(base)
    const nanGrams = MealNutritionEstimator.estimateItem('米饭', '主食', Number.NaN)
    expect(Number.isFinite(nanGrams.nutrition.kcal) && nanGrams.grams > 0.0).toBe(true)
  })
})
