package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFoodFactsTest {

    @Test
    fun parsesNutellaStylePayload() {
        val json = """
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
        """.trimIndent()
        val outcome = OpenFoodFacts.parseResponse(json)
        val found = outcome as OpenFoodFacts.Outcome.Found
        val rec = found.result.record
        assertEquals("3017620422003", found.result.barcode)
        assertEquals("Nutella", rec.product.name)
        assertEquals("Nutella, Ferrero", rec.product.manufacturer)
        assertEquals("400 g", rec.product.netContent)
        assertTrue(rec.nutritionText.contains("能量"))
        assertTrue(rec.nutritionText.contains("2252"))
        assertTrue(rec.nutritionText.contains("蛋白质"))
        assertTrue(rec.nutritionText.contains("钠"))
        // 0.0428 g → 42.8 mg
        assertTrue(rec.nutritionText.contains("42.8") || rec.nutritionText.contains("43"))
        assertTrue(rec.ingredientsRaw.contains("sugar"))
    }

    @Test
    fun statusZeroIsNotFound() {
        val json = """{"code":"123","status":0,"status_verbose":"product not found"}"""
        val outcome = OpenFoodFacts.parseResponse(json, "123")
        assertTrue(outcome is OpenFoodFacts.Outcome.NotFound)
        assertEquals("123", (outcome as OpenFoodFacts.Outcome.NotFound).barcode)
    }

    @Test
    fun prefersChineseNameAndIngredients() {
        val json = """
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
        """.trimIndent()
        val found = OpenFoodFacts.parseResponse(json) as OpenFoodFacts.Outcome.Found
        assertEquals("中文名", found.result.record.product.name)
        assertTrue(found.result.record.ingredientsRaw.contains("白砂糖"))
    }

    @Test
    fun fallsBackSaltToSodiumWhenSodiumMissing() {
        val json = """
            {
              "code": "1",
              "status": 1,
              "product": {
                "product_name": "X",
                "nutriments": { "salt_100g": 1.0 }
              }
            }
        """.trimIndent()
        val found = OpenFoodFacts.parseResponse(json) as OpenFoodFacts.Outcome.Found
        // 1g 盐 ≈ 400mg 钠
        assertTrue(found.result.record.nutritionText.contains("400"))
    }
}
