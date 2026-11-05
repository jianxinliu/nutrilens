package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDedupeTest {

    @Test
    fun historyKeyIgnoresImagePath() {
        val a = history(id = 1, createdAt = 10, kind = "product", title = "坚果", rawText = "raw", imagePath = "/a.jpg")
        val b = history(id = 2, createdAt = 10, kind = "product", title = "坚果", rawText = "raw", imagePath = "/b.jpg")
        assertEquals(BackupDedupe.historyKey(a), BackupDedupe.historyKey(b))
    }

    @Test
    fun mealKeyIgnoresImagePathAndNutritionColumns() {
        val a = meal(id = 1, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[]}", imagePath = "/a.jpg", kcal = 100.0)
        val b = meal(id = 2, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[]}", imagePath = null, kcal = null)
        assertEquals(BackupDedupe.mealKey(a), BackupDedupe.mealKey(b))
    }

    @Test
    fun duplicateHistoryIdsKeepsSmallestId() {
        val keep = history(id = 3, createdAt = 1, kind = "product", title = "A", rawText = "x")
        val drop1 = history(id = 7, createdAt = 1, kind = "product", title = "A", rawText = "x")
        val drop2 = history(id = 9, createdAt = 1, kind = "product", title = "A", rawText = "x")
        val unique = history(id = 4, createdAt = 2, kind = "product", title = "B", rawText = "y")
        val ids = BackupDedupe.duplicateHistoryIds(listOf(drop1, keep, unique, drop2))
        assertEquals(listOf(7L, 9L), ids.sorted())
    }

    @Test
    fun duplicateMealIdsEmptyWhenNoDupes() {
        val a = meal(id = 1, eatenAt = 1, mealType = "早餐", itemsJson = "a")
        val b = meal(id = 2, eatenAt = 2, mealType = "早餐", itemsJson = "a")
        assertTrue(BackupDedupe.duplicateMealIds(listOf(a, b)).isEmpty())
    }

    @Test
    fun duplicateMealIdsKeepsSmallestId() {
        val keep = meal(id = 2, eatenAt = 5, mealType = "晚餐", itemsJson = "{\"x\":1}")
        val drop = meal(id = 8, eatenAt = 5, mealType = "晚餐", itemsJson = "{\"x\":1}")
        assertEquals(listOf(8L), BackupDedupe.duplicateMealIds(listOf(drop, keep)))
    }

    private fun history(
        id: Long,
        createdAt: Long,
        kind: String,
        title: String,
        rawText: String,
        imagePath: String? = null
    ) = HistoryEntity(
        id = id,
        createdAt = createdAt,
        title = title,
        rawText = rawText,
        verdictLevel = "ok",
        verdictTitle = "t",
        verdictSummary = "s",
        energyKJ = 0,
        sodiumMg = 0,
        sugarG = 0.0,
        imagePath = imagePath,
        kind = kind
    )

    private fun meal(
        id: Long,
        eatenAt: Long,
        mealType: String,
        itemsJson: String,
        imagePath: String? = null,
        kcal: Double? = null
    ) = MealEntity(
        id = id,
        eatenAt = eatenAt,
        mealType = mealType,
        imagePath = imagePath,
        itemsJson = itemsJson,
        kcalMid = kcal,
        source = "test",
        createdAt = eatenAt
    )
}
