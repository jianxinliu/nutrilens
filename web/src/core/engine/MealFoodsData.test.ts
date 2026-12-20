import { describe, expect, test } from 'vitest'
import { MealFoodsData } from './MealFoodsData'
import { MealLog } from './MealLog'
import type { MealFood } from './MealLog'

/**
 * Invariants for the hand-curated meal-food catalog.
 *
 * These deliberately avoid pinning an exact entry count or exact id list so the catalog can
 * keep growing; every assertion is a lower/upper bound rather than an equality on the dataset.
 */
describe('MealFoodsData', () => {
  const foods = MealFoodsData.foods

  test('catalog has at least 150 entries with unique ids', () => {
    expect(foods.length).toBeGreaterThanOrEqual(150)
    const ids = foods.map((food) => food.id)
    expect(new Set(ids).size).toBe(ids.length)
  })

  test('ids are non-empty lowercase slugs', () => {
    const slug = /^[a-z0-9_]+$/
    foods.forEach((food) => {
      expect(food.id.length).toBeGreaterThan(0)
      expect(slug.test(food.id)).toBe(true)
    })
  })

  test('names are non-blank and aliases are non-empty', () => {
    foods.forEach((food) => {
      expect(food.name.length).toBeGreaterThan(0)
      expect(food.name.trim()).toBe(food.name)
      food.aliases.forEach((alias) => {
        expect(alias.length).toBeGreaterThan(0)
      })
    })
  })

  test('categories are non-empty and cover at least ten', () => {
    foods.forEach((food) => {
      expect(food.category.length).toBeGreaterThan(0)
    })
    const categories = foods.map((food) => food.category)
    expect(new Set(categories).size).toBeGreaterThanOrEqual(MIN_DISTINCT_CATEGORIES)
  })

  test('base grams and per100g values stay within plausible ranges', () => {
    foods.forEach((food) => {
      expect(food.baseGrams).toBeGreaterThanOrEqual(5.0)
      expect(food.baseGrams).toBeLessThanOrEqual(600.0)
      const n = food.per100g
      expect(n.kcal).toBeGreaterThanOrEqual(0.0)
      expect(n.kcal).toBeLessThanOrEqual(950.0)
      expect(n.protein).toBeGreaterThanOrEqual(0.0)
      expect(n.protein).toBeLessThanOrEqual(100.0)
      expect(n.fat).toBeGreaterThanOrEqual(0.0)
      expect(n.fat).toBeLessThanOrEqual(100.0)
      expect(n.carbs).toBeGreaterThanOrEqual(0.0)
      expect(n.carbs).toBeLessThanOrEqual(100.0)
      expect(n.fiber).toBeGreaterThanOrEqual(0.0)
      expect(n.fiber).toBeLessThanOrEqual(100.0)
      // Every food must stay within 5000 mg sodium per 100 g, except the one documented
      // dried-seafood outlier: 虾皮/dried_shrimp legitimately sits at ~5058 mg.
      const sodiumCeiling = food.id === 'dried_shrimp' ? 6000.0 : 5000.0
      expect(n.sodium).toBeGreaterThanOrEqual(0.0)
      expect(n.sodium).toBeLessThanOrEqual(sodiumCeiling)
    })
  })

  test('stated energy is within forty percent of macronutrient estimate', () => {
    // kcal should roughly agree with 4*protein + 4*carbs + 9*fat. The 40% band leaves room for
    // fibre-heavy vegetables and rounding. Alcoholic drinks are excluded: ethanol contributes
    // ~7 kcal/g which the 4/4/9 macro estimate does not model, so their stated energy is legitimately higher.
    foods.filter((food) => !isAlcoholicDrink(food)).forEach((food) => {
      const n = food.per100g
      const fromMacros = 4.0 * n.protein + 4.0 * n.carbs + 9.0 * n.fat
      const larger = Math.max(n.kcal, fromMacros)
      if (larger > 0.0) {
        const deviation = Math.abs(n.kcal - fromMacros) / larger
        expect(deviation, `energy mismatch for id=${food.id}`).toBeLessThanOrEqual(0.40)
      }
    })
  })

  test('resolve food returns same entry for sampled ids', () => {
    foods.slice(0, 20).forEach((food) => {
      const resolved = MealLog.resolveFood(food.id)
      expect(resolved).not.toBeNull()
      expect(resolved).toEqual(food)
    })
  })
})

const MIN_DISTINCT_CATEGORIES = 10

const ALCOHOL_MARKERS = [
  '啤酒', '红酒', '白酒', '黄酒', '米酒', '清酒', '鸡尾酒', '酒',
  'wine', 'beer', 'liquor', 'whisky', 'whiskey', 'vodka', 'cocktail', 'sake'
]

function isAlcoholicDrink(food: MealFood): boolean {
  if (food.category !== '饮品') return false
  const id = food.id.toLowerCase()
  const name = food.name.toLowerCase()
  return ALCOHOL_MARKERS.some((marker) => name.includes(marker) || id.includes(marker))
}
