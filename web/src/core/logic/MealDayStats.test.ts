/**
 * [INPUT]: 依赖 ./MealDayStats 与 ./MealItemsCodec、../app/Navigation 的 mealFoodEntry/mealJournalMeta、../data/Entities 的 MealEntity、../engine/MealLog 的 FoodNutrition、../engine/DietQuality 的 DietQuality/DietStatus/SpecialGroup、../engine/GlycemicIndex 的 GlycemicGrade
 * [OUTPUT]: 验证当天餐食聚合、膳食结构评估与升糖负担（对应 Android MealDayStatsTest）
 * [POS]: MealDayStats 的 11 个用例
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { mealFoodEntry, mealJournalMeta } from '../app/Navigation'
import type { MealFoodEntry } from '../app/Navigation'
import type { MealEntity } from '../data/Entities'
import { DietQuality, DietStatus, SpecialGroup } from '../engine/DietQuality'
import { GlycemicGrade } from '../engine/GlycemicIndex'
import { FoodNutrition } from '../engine/MealLog'
import { MealItemsCodec } from './MealItemsCodec'
import { MealDayStats, glycemicBurden } from './MealDayStats'

function meal(
  id: number,
  type: string,
  foods: MealFoodEntry[],
  extra: Partial<MealEntity> = {},
): MealEntity {
  return {
    id,
    eatenAt: id,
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
    createdAt: id,
    updatedAt: id,
    ...extra,
  }
}

describe('MealDayStats', () => {
  test('aggregatesMealCountFoodsAndCategoriesInAllOrder', () => {
    const meals = [
      meal(1, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' }), mealFoodEntry({ name: '青菜', category: '蔬菜' })]),
      meal(2, '晚餐', [mealFoodEntry({ name: '鸡蛋', category: '蛋白质' })]),
    ]

    const stats = MealDayStats.compute(meals)

    expect(stats.mealCount).toBe(2)
    expect(stats.foods.map((it) => it.name)).toEqual(['米饭', '青菜', '鸡蛋'])
    // 分类去重并按 MealCategories.ALL 顺序：主食 → 蛋白质 → 蔬菜
    expect(stats.categories).toEqual(['主食', '蛋白质', '蔬菜'])
    expect(stats.hasVegetable).toBe(true)
    expect(stats.hasProtein).toBe(true)
  })

  test('categoriesAreDeduplicated', () => {
    const meals = [
      meal(1, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' }), mealFoodEntry({ name: '面条', category: '主食' })]),
    ]

    const stats = MealDayStats.compute(meals)

    expect(stats.categories).toEqual(['主食'])
  })

  test('noVegetableOrProteinFlagsAreFalse', () => {
    const stats = MealDayStats.compute([
      meal(1, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' })]),
    ])

    expect(stats.hasVegetable).toBe(false)
    expect(stats.hasProtein).toBe(false)
  })

  test('emptyMealsYieldEmptyStats', () => {
    const stats = MealDayStats.compute([])

    expect(stats.mealCount).toBe(0)
    expect(stats.foods).toEqual([])
    expect(stats.categories).toEqual([])
    expect(stats.hasVegetable).toBe(false)
  })

  test('reportHasTenCoreDimensionsAndFoodKinds', () => {
    const meals = [
      meal(1, '午餐', [
        mealFoodEntry({ name: '米饭', category: '主食' }),
        mealFoodEntry({ name: '青菜', category: '蔬菜' }),
        mealFoodEntry({ name: '鸡蛋', category: '蛋白质' }),
      ]),
    ]

    const report = MealDayStats.compute(meals).report

    expect(report.dimensions).toHaveLength(10)
    expect(report.foodKinds).toBe(3)
    expect(report.foodKindTarget).toBe(DietQuality.FOOD_KIND_TARGET)
    expect(report.special).toEqual([])
  })

  test('glycemicBurdenUsesMealCarbs', () => {
    const m = meal(1, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' })], {
      kcalMid: 500.0,
      carbG: 80.0,
    })
    const burden = glycemicBurden(m)
    expect(burden.grade).toBe(GlycemicGrade.HIGH)
    expect(burden.detail).toContain('升糖负担高')
  })

  test('glycemicBurdenIsNullWithoutCarbs', () => {
    const m = meal(2, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' })])
    expect(glycemicBurden(m).grade).toBeNull()
  })

  test('cookingReachesOilSaltDimension', () => {
    const meals = [
      meal(1, '午餐', [mealFoodEntry({ name: '红烧肉', category: '蛋白质', cooking: 'braised' })]),
    ]

    const oil = MealDayStats.compute(meals).report.dimensions.find((it) => it.id === DietQuality.ID_OIL_SALT)!

    // 名称里没有「炸」或「腌」，靠做法 key 也能识别出重油
    expect(oil.status).toBe(DietStatus.INFO)
  })

  test('specialGroupsAppendExtraDimensions', () => {
    const meals = [meal(1, '午餐', [mealFoodEntry({ name: '米饭', category: '主食' })])]

    const report = MealDayStats.compute(meals, 0, new Set([SpecialGroup.ELDERLY])).report

    expect(report.special.length > 0).toBe(true)
    expect(report.special.every((it) => it.id.startsWith('g_') || it.title.trim() !== '')).toBe(true)
  })

  test('entityTagsFlowIntoStructureReport', () => {
    const singleFried = [
      meal(1, '午餐', [
        mealFoodEntry({ name: '自制鸡腿', category: '蛋白质', tags: new Set(['fried']) }),
        mealFoodEntry({ name: '米饭', category: '主食' }),
      ]),
    ]
    // 实体 tags 能流入结构评估；单次炸只 INFO
    const info = MealDayStats.compute(singleFried).report.dimensions.find((it) => it.id === DietQuality.ID_OIL_SALT)!
    expect(info.status).toBe(DietStatus.INFO)

    const friedAndPickled = [
      meal(2, '午餐', [
        mealFoodEntry({ name: '自制鸡腿', category: '蛋白质', tags: new Set(['fried']) }),
        mealFoodEntry({ name: '榨菜', category: '蔬菜', tags: new Set(['pickled_salted']) }),
      ]),
    ]
    const warn = MealDayStats.compute(friedAndPickled).report.dimensions.find((it) => it.id === DietQuality.ID_OIL_SALT)!
    expect(warn.status).toBe(DietStatus.WARN)
  })

  test('zeroKcalDrinkKeepsSodiumAndRangeContainsTotal', () => {
    const rice = new FoodNutrition(200.0, 4.0, 0.5, 44.0, 0.6, 2.0)
    const meals = [
      // 合计列有值时以列为准：覆盖「零热量但含钠」不能被热量过滤掉。
      meal(1, '加餐', [], { kcalMid: 0.0, sodiumMg: 8.0 }),
      meal(2, '午餐', [
        mealFoodEntry({ name: '米饭', category: '主食', nutrition: rice, kcalMin: 180.0, kcalMax: 220.0 }),
      ]),
    ]
    const stats = MealDayStats.compute(meals)
    // 咖啡 8 + 米饭 2，零热量饮品的钠不能被丢掉。
    expect(stats.nutrition!.sodium).toBeCloseTo(10.0, 2)
    const total = stats.nutrition!.kcal
    expect(total).toBeGreaterThanOrEqual(stats.kcalMin!)
    expect(total).toBeLessThanOrEqual(stats.kcalMax!)
  })
})
