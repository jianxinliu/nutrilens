package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.nio.file.Files

class MealReviewStoreTest {

    @Test
    fun mealReviewRoundTripsAndSignatureMismatchIsMiss() {
        val dir = Files.createTempDirectory("meal-review-test").toFile()
        try {
            val store = MealReviewStore(dir)
            val review = StoredReview("这餐搭配不错。", "sig-a", 1234L)
            store.saveMeal(7L, review)
            assertEquals(review, store.loadMeal(7L))
            assertEquals(review, store.loadMeal(7L, "sig-a"))
            assertNull(store.loadMeal(7L, "sig-b"))
            store.deleteMeal(7L)
            assertNull(store.loadMeal(7L))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun allDaysListsEachDayOnce() {
        val dir = Files.createTempDirectory("all-days-review-test").toFile()
        try {
            val store = MealReviewStore(dir)
            store.saveDay("20261101", StoredReview("第一天。", "s1", 100L))
            store.saveDay("20261102", StoredReview("第二天。", "s2", 200L))
            store.saveMeal(1L, StoredReview("单餐。", "m1", 300L))
            val days = store.allDays()
            assertEquals(setOf("20261101", "20261102"), days.keys)
            assertEquals("第二天。", days.getValue("20261102").text)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun dayReviewIsStoredSeparately() {
        val dir = Files.createTempDirectory("day-review-test").toFile()
        try {
            val store = MealReviewStore(dir)
            val review = StoredReview("今天结构较均衡。", "day-sig", 4567L)
            store.saveDay("20261103", review)
            assertNotNull(store.loadDay("20261103", "day-sig"))
            assertNull(store.loadMeal(20261103L))
            store.deleteDay("20261103")
            assertNull(store.loadDay("20261103"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
