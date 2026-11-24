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
    fun mealIdentityKeySeparatesTwoMealsCreatedTogether() {
        val rice = meal(id = 1, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[{\"name\":\"米饭\"}]}")
        val noodles = meal(id = 2, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[{\"name\":\"面条\"}]}")
        org.junit.Assert.assertNotEquals(BackupDedupe.mealIdentityKey(rice), BackupDedupe.mealIdentityKey(noodles))
    }

    @Test
    fun mealIdentityKeyKeepsSameMealAfterJournalEdit() {
        val before = meal(id = 1, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[{\"name\":\"米饭\"}],\"journal\":{}}")
        val after = meal(id = 1, eatenAt = 20, mealType = "午餐", itemsJson = "{\"items\":[{\"name\":\"米饭\"}],\"journal\":{\"satiety\":\"刚好\"}}")
        org.junit.Assert.assertEquals(BackupDedupe.mealIdentityKey(before), BackupDedupe.mealIdentityKey(after))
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

    @Test
    fun memoryKeyTrimsContentAndIgnoresTimestamps() {
        val a = memory(id = 1, category = "profile", content = " 35 岁 ", firstSeenAt = 1, lastSeenAt = 2)
        val b = memory(id = 2, category = "profile", content = "35 岁", firstSeenAt = 9, lastSeenAt = 9)
        assertEquals(BackupDedupe.memoryKey(a), BackupDedupe.memoryKey(b))
    }

    @Test
    fun duplicateMemoryIdsKeepsSmallestId() {
        val keep = memory(id = 4, category = "goal", content = "减脂")
        val drop = memory(id = 11, category = "goal", content = "减脂")
        val other = memory(id = 5, category = "goal", content = "增肌")
        assertEquals(listOf(11L), BackupDedupe.duplicateMemoryIds(listOf(drop, keep, other)))
    }

    @Test
    fun duplicateConsultIdsUsesCreatedAtTitleAndMessages() {
        val keep = consult(id = 1, createdAt = 10, title = "怎么补", messagesJson = "[1]")
        val drop = consult(id = 3, createdAt = 10, title = "怎么补", messagesJson = "[1]")
        val different = consult(id = 2, createdAt = 10, title = "怎么补", messagesJson = "[2]")
        assertEquals(listOf(3L), BackupDedupe.duplicateConsultIds(listOf(drop, keep, different)))
    }

    @Test
    fun duplicateWaterIdsKeepsSmallestId() {
        val keep = WaterEntity(id = 2, at = 100, ml = 250)
        val drop = WaterEntity(id = 9, at = 100, ml = 250)
        val other = WaterEntity(id = 3, at = 100, ml = 500)
        assertEquals(listOf(9L), BackupDedupe.duplicateWaterIds(listOf(drop, keep, other)))
    }

    @Test
    fun duplicateSampleHistoryIdsIgnoreCreatedAt() {
        // 新设备启动会自动播入同样的示例，恢复时不该因为生成时间不同留下两份
        val seeded = history(id = 1, createdAt = 100, kind = "nutrition", title = "示例", rawText = "raw", isSample = true)
        val imported = history(id = 5, createdAt = 900, kind = "nutrition", title = "示例", rawText = "raw", isSample = true)
        assertEquals(listOf(5L), BackupDedupe.duplicateHistoryIds(listOf(seeded, imported)))
    }

    @Test
    fun duplicateSampleHistoryIdsKeepDifferentContent() {
        val a = history(id = 1, createdAt = 100, kind = "nutrition", title = "示例A", rawText = "raw", isSample = true)
        val b = history(id = 2, createdAt = 200, kind = "nutrition", title = "示例B", rawText = "raw", isSample = true)
        assertTrue(BackupDedupe.duplicateHistoryIds(listOf(a, b)).isEmpty())
    }

    private fun history(
        id: Long,
        createdAt: Long,
        kind: String,
        title: String,
        rawText: String,
        imagePath: String? = null,
        isSample: Boolean = false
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
        kind = kind,
        isSample = isSample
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

    private fun memory(
        id: Long,
        category: String,
        content: String,
        firstSeenAt: Long = 1L,
        lastSeenAt: Long = 1L
    ) = MemoryEntity(
        id = id,
        category = category,
        content = content,
        source = "test",
        firstSeenAt = firstSeenAt,
        lastSeenAt = lastSeenAt,
        mentions = 1,
        status = "active"
    )

    private fun consult(
        id: Long,
        createdAt: Long,
        title: String,
        messagesJson: String
    ) = ConsultSessionEntity(
        id = id,
        title = title,
        messagesJson = messagesJson,
        createdAt = createdAt,
        updatedAt = createdAt,
        pinned = false
    )
}
