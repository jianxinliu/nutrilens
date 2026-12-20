import { describe, expect, test } from 'vitest'
import {
  OpenFoodFacts,
  type OpenFoodFactsFound,
  type OpenFoodFactsNotFound
} from './OpenFoodFacts'

describe('OpenFoodFacts', () => {
  test('parsesNutellaStylePayload', () => {
    const json = `
      {
        "code": "3017620422003",
        "status": 1,
        "product": {
          "product_name": "Nutella",
          "brands": "Nutella, Ferrero",
          "quantity": "400 g",
          "ingredients_text": "sugar, palm oil",
          "nutrition_data_per": "100g",
          "conservation_conditions": "Store in a cool dry place",
          "nutriments": {
            "energy-kj_100g": 2252,
            "energy-kcal_100g": 539,
            "proteins_100g": 6.3,
            "fat_100g": 30.9,
            "saturated-fat_100g": 10.6,
            "carbohydrates_100g": 57.5,
            "sugars_100g": 56.3,
            "fiber_100g": 0,
            "salt_100g": 0.107,
            "sodium_100g": 0.0428
          }
        }
      }
    `.trim()
    const outcome = OpenFoodFacts.parseResponse(json)
    const found = outcome as OpenFoodFactsFound
    const rec = found.result.record
    expect(found.result.barcode).toBe('3017620422003')
    expect(rec.product.name).toBe('Nutella')
    expect(rec.product.manufacturer).toBe('Nutella, Ferrero')
    expect(rec.product.netContent).toBe('400 g')
    expect(rec.nutritionText).toContain('能量')
    expect(rec.nutritionText).toContain('2252')
    expect(rec.nutritionText).toContain('蛋白质')
    expect(rec.nutritionText).toContain('钠')
    // 0.0428 g → 42.8 mg
    expect(rec.nutritionText.includes('42.8') || rec.nutritionText.includes('43')).toBe(true)
    expect(rec.ingredientsRaw).toContain('sugar')
  })

  test('statusZeroIsNotFound', () => {
    const json = `{"code":"123","status":0,"status_verbose":"product not found"}`
    const outcome = OpenFoodFacts.parseResponse(json, '123')
    expect(outcome.kind).toBe('notFound')
    expect((outcome as OpenFoodFactsNotFound).barcode).toBe('123')
  })

  test('prefersChineseNameAndIngredients', () => {
    const json = `
      {
        "code": "690123",
        "status": 1,
        "product": {
          "product_name": "English Name",
          "product_name_zh": "中文名",
          "ingredients_text": "sugar",
          "ingredients_text_zh": "白砂糖，食用油",
          "nutriments": { "energy-kj_100g": 100 }
        }
      }
    `.trim()
    const found = OpenFoodFacts.parseResponse(json) as OpenFoodFactsFound
    expect(found.result.record.product.name).toBe('中文名')
    expect(found.result.record.ingredientsRaw).toContain('白砂糖')
  })

  test('fallsBackSaltToSodiumWhenSodiumMissing', () => {
    const json = `
      {
        "code": "1",
        "status": 1,
        "product": {
          "product_name": "X",
          "nutriments": { "salt_100g": 1.0 }
        }
      }
    `.trim()
    const found = OpenFoodFacts.parseResponse(json) as OpenFoodFactsFound
    // 1g 盐 ≈ 400mg 钠
    expect(found.result.record.nutritionText).toContain('400')
  })
})
