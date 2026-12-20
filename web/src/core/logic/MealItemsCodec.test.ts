/**
 * [INPUT]: 依赖 ./MealItemsCodec、../app/Navigation 的 mealFoodEntry/mealJournalMeta/journalShortSummary、../engine/MealLog 的 FoodNutrition、../engine/MealNutritionEstimator 的 NutritionSource
 * [OUTPUT]: 验证 itemsJson 编解码与向后兼容（对应 Android MealItemsCodecTest）
 * [POS]: MealItemsCodec 的 11 个用例
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { journalShortSummary, mealFoodEntry, mealJournalMeta } from '../app/Navigation'
import { FoodNutrition } from '../engine/MealLog'
import { NutritionSource } from '../engine/MealNutritionEstimator'
import { MealItemsCodec } from './MealItemsCodec'

describe('MealItemsCodec', () => {
  test('roundTripPreservesNameCategoryAndReview', () => {
    const foods = [
      mealFoodEntry({ name: '米饭', category: '主食' }),
      mealFoodEntry({ name: '番茄炒蛋', category: '蛋白质' }),
    ]
    const decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, '这一餐有主食也有蛋白质。'))

    expect(decoded.foods).toEqual(foods)
    expect(decoded.review).toBe('这一餐有主食也有蛋白质。')
  })

  test('emptyFoodsRoundTrip', () => {
    const decoded = MealItemsCodec.decode(MealItemsCodec.encode([], ''))

    expect(decoded.foods).toEqual([])
    expect(decoded.review).toBe('')
  })

  test('emptyNameIsDroppedOnDecode', () => {
    const json = '{"items":[{"name":"","category":"主食"},{"name":"米饭","category":"主食"}],"review":""}'
    const decoded = MealItemsCodec.decode(json)

    expect(decoded.foods).toHaveLength(1)
    expect(decoded.foods[0]!.name).toBe('米饭')
  })

  test('malformedJsonReturnsEmptyDecoded', () => {
    const decoded = MealItemsCodec.decode('not json at all')

    expect(decoded.foods).toEqual([])
    expect(decoded.review).toBe('')
  })

  test('emptyJsonObjectYieldsEmptyDecoded', () => {
    const decoded = MealItemsCodec.decode('{}')

    expect(decoded.foods).toEqual([])
    expect(decoded.review).toBe('')
  })

  test('categoryIsNormalizedOnDecode', () => {
    // decode 只按 name 非空保留条目，category 走 MealCategories.normalize：
    // 「水果类」→ 水果，未知值 → 其他。
    const json =
      '{"items":[{"name":"苹果","category":"水果类"},{"name":"神秘食物","category":"zzz"}],"review":""}'
    const decoded = MealItemsCodec.decode(json)

    expect(decoded.foods).toHaveLength(2)
    expect(decoded.foods[0]!.category).toBe('水果')
    expect(decoded.foods[1]!.category).toBe('其他')
  })

  test('roundTripPreservesAttributeTags', () => {
    const foods = [
      mealFoodEntry({ name: '炸鸡', category: '蛋白质', tags: new Set(['fried', 'poultry']) }),
      mealFoodEntry({ name: '燕麦粥', category: '主食', tags: new Set(['whole_grain']) }),
    ]
    const decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, '有油炸也有全谷。'))

    expect(decoded.foods).toEqual(foods)
  })

  test('decodeDropsUnknownTags', () => {
    const json =
      '{"items":[{"name":"炸鸡","category":"蛋白质","tags":["fried","bogus","poultry"]}],"review":""}'
    const decoded = MealItemsCodec.decode(json)

    expect(decoded.foods[0]!.tags).toEqual(new Set(['fried', 'poultry']))
  })

  test('roundTripPreservesNutritionAndJournalMeta', () => {
    const nut = new FoodNutrition(285.0, 24.0, 8.5, 28.0, 3.2, 410.0)
    const foods = [
      mealFoodEntry({
        name: '烤鸡胸沙拉',
        category: '蛋白质',
        tags: new Set(['poultry', 'dark_veg']),
        grams: 220.0,
        cooking: 'stir_fry',
        nutrition: nut,
        kcalMin: 250.0,
        kcalMax: 320.0,
        nutritionSource: NutritionSource.LOCAL_TABLE_CALIBRATED,
        nutritionNote: '按本地食物表校准',
      }),
    ]
    const journal = mealJournalMeta({
      context: '自制',
      satiety: '刚好',
      feelings: new Set(['精力好', '很满足']),
      note: '下午状态不错',
    })
    const encoded = MealItemsCodec.encode(foods, '蛋白充足', journal)
    const decoded = MealItemsCodec.decode(encoded)

    expect(decoded.foods).toEqual(foods)
    expect(decoded.journal).toEqual(journal)
    expect(journalShortSummary(decoded.journal)).toContain('自制')
    expect(journalShortSummary(decoded.journal)).toContain('精力好')
  })

  test('roundTripKeepsVolumeAndAcceptsNumericStrings', () => {
    const foods = [mealFoodEntry({ name: '蜂蜜水', category: '其他', volumeMl: 250 })]
    const decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, ''))
    expect(decoded.foods[0]!.volumeMl).toBe(250)

    const json =
      '{"items":[{"name":"米饭","category":"主食","grams":"150","kcal":"180","protein":"3.5","fat":"0.4","carbs":"39","fiber":"0.6","sodium":"2"}],"review":""}'
    const rice = MealItemsCodec.decode(json).foods[0]!
    expect(rice.grams).toBeCloseTo(150.0, 2)
    expect(rice.nutrition!.kcal).toBeCloseTo(180.0, 2)
    expect(rice.nutrition!.carbs).toBeCloseTo(39.0, 2)
  })

  test('nonFiniteNutritionIsDroppedRatherThanStored', () => {
    const bad = mealFoodEntry({
      name: '坏数据',
      category: '其他',
      nutrition: null,
      kcalMin: Number.NaN,
      kcalMax: Number.POSITIVE_INFINITY,
    })
    const decoded = MealItemsCodec.decode(MealItemsCodec.encode([bad], ''))
    expect(decoded.foods[0]!.kcalMin).toBeNull()
    expect(decoded.foods[0]!.kcalMax).toBeNull()
  })
})
