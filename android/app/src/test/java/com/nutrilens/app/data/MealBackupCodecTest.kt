package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MealBackupCodecTest {

    private val sample = MealEntity(
        id = 0,
        eatenAt = 1_700_000_000_000,
        mealType = "午餐",
        imagePath = "/data/x/meal_1.jpg",
        itemsJson = "{\"items\":[{\"name\":\"米饭\",\"foodId\":\"rice\",\"grams\":150.0}],\"unmatchedNames\":[]}",
        kcalMid = 512.0,
        proteinG = 12.5,
        fatG = 8.0,
        carbG = 95.0,
        fiberG = 2.0,
        sodiumMg = 620.0,
        source = "ai",
        createdAt = 1_700_000_100_000
    )

    @Test
    fun roundTripPreservesFieldsAndNestedJson() {
        val encoded = MealBackupCodec.encode(sample, "meal_1.jpg")
        val decoded = MealBackupCodec.decode(encoded, "/restored/meal_1.jpg")

        assertEquals(sample.eatenAt, decoded.eatenAt)
        assertEquals(sample.mealType, decoded.mealType)
        // itemsJson 是内嵌 JSON 文本，必须原样往返（转义正确）
        assertEquals(sample.itemsJson, decoded.itemsJson)
        assertEquals(sample.kcalMid, decoded.kcalMid)
        assertEquals(sample.proteinG, decoded.proteinG)
        assertEquals(sample.fatG, decoded.fatG)
        assertEquals(sample.carbG, decoded.carbG)
        assertEquals(sample.fiberG, decoded.fiberG)
        assertEquals(sample.sodiumMg, decoded.sodiumMg)
        assertEquals(sample.source, decoded.source)
        assertEquals(sample.createdAt, decoded.createdAt)
        assertEquals(sample.createdAt, decoded.updatedAt)
        assertEquals("/restored/meal_1.jpg", decoded.imagePath)
    }

    @Test
    fun updatedAtRoundTripsAndNeverPrecedesCreatedAt() {
        val edited = sample.copy(updatedAt = sample.createdAt + 5_000)
        val decoded = MealBackupCodec.decode(MealBackupCodec.encode(edited), null)
        assertEquals(edited.updatedAt, decoded.updatedAt)

        val stale = """{"createdAt":200,"updatedAt":100,"eatenAt":50,"mealType":"午餐","itemsJson":"{}"}"""
        assertEquals(200L, MealBackupCodec.decode(stale, null).updatedAt)
    }

    @Test
    fun nullNutritionStaysNull() {
        val meal = sample.copy(kcalMid = null, proteinG = null, fatG = null, carbG = null, fiberG = null, sodiumMg = null)
        val decoded = MealBackupCodec.decode(MealBackupCodec.encode(meal), null)
        assertNull(decoded.kcalMid)
        assertNull(decoded.proteinG)
        assertNull(decoded.sodiumMg)
        assertNull(decoded.imagePath)
    }

    @Test
    fun invalidMealTypeFallsBackToSnack() {
        val decoded = MealBackupCodec.decode("{\"mealType\":\"随便\",\"eatenAt\":1,\"itemsJson\":\"{}\"}", null)
        assertEquals("加餐", decoded.mealType)
    }

    @Test
    fun missingOptionalFieldsUseDefaults() {
        val decoded = MealBackupCodec.decode("{\"eatenAt\":42}", null, now = 999L)
        assertEquals(42L, decoded.eatenAt)
        assertEquals(999L, decoded.createdAt)
        assertEquals(999L, decoded.updatedAt)
        assertEquals("加餐", decoded.mealType)
        assertEquals("backup", decoded.source)
        assertEquals("{\"items\":[]}", decoded.itemsJson)
        assertNull(decoded.kcalMid)
    }

    @Test
    fun multiImageEncodesFirstAsImageAndRestAsArray() {
        val encoded = MealBackupCodec.encode(sample, listOf("meal_1.jpg", "meal_2.jpg"))

        assertEquals(true, encoded.contains("\"image\":\"meal_1.jpg\""))
        assertEquals(true, encoded.contains("\"images\":[\"meal_1.jpg\",\"meal_2.jpg\"]"))
    }

    @Test
    fun singleImageOmitsArray() {
        val encoded = MealBackupCodec.encode(sample, listOf("meal_1.jpg"))

        assertEquals(true, encoded.contains("\"image\":\"meal_1.jpg\""))
        assertEquals(false, encoded.contains("\"images\""))
    }

    @Test
    fun blankImageNamesAreDropped() {
        val encoded = MealBackupCodec.encode(sample, listOf("", "  ", "meal_1.jpg"))

        assertEquals(true, encoded.contains("\"image\":\"meal_1.jpg\""))
        assertEquals(false, encoded.contains("\"images\""))
    }

    @Test
    fun nonObjectJsonThrows() {
        assertThrows(IllegalArgumentException::class.java) {
            MealBackupCodec.decode("[]", null)
        }
    }
}
