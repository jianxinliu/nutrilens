package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealReviewTest {

    private val eatenAt = 1_762_000_000_000L

    private fun at(hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun meal(
        mealType: String = "午餐",
        foods: List<String> = listOf("米饭", "番茄炒蛋"),
        categories: List<String> = listOf("主食", "蛋白质")
    ) = DayMealInput(
        mealType = mealType,
        eatenAt = eatenAt,
        foods = foods,
        categories = categories,
        review = "结构不错"
    )

    @Test
    fun dayUserTextContainsMealTypeFoodsCategoriesAndWater() {
        val input = DayReviewInput(dateLabel = "2026-11-05", meals = listOf(meal()), waterMl = 550)

        val text = MealReview.dayUserText(input)

        assertTrue(text.contains("2026-11-05"))
        assertTrue(text.contains("午餐"))
        assertTrue(text.contains("米饭"))
        assertTrue(text.contains("番茄炒蛋"))
        assertTrue(text.contains("（主食、蛋白质）"))
        assertTrue(text.contains("饮水：约 550 ml"))
    }

    @Test
    fun emptyMealsGiveNoRecordText() {
        val text = MealReview.dayUserText(DayReviewInput(dateLabel = "2026-11-05", meals = emptyList()))

        assertTrue(text.contains("今天还没有记录任何餐食"))
    }

    @Test
    fun emptyFoodsFallBackToPlaceholder() {
        val text = MealReview.dayUserText(
            DayReviewInput("2026-11-05", listOf(meal(foods = emptyList(), categories = emptyList())))
        )

        assertTrue(text.contains("未记录具体食物"))
    }

    @Test
    fun signatureIsStableForSameInput() {
        val input = DayReviewInput("2026-11-05", listOf(meal()), waterMl = 300)

        assertEquals(MealReview.daySignature(input), MealReview.daySignature(input.copy(meals = listOf(meal()))))
    }

    @Test
    fun signatureSensitiveToDateFoodsCategoriesAndWater() {
        val base = DayReviewInput("2026-11-05", listOf(meal()), waterMl = 300)
        val baseSig = MealReview.daySignature(base)

        assertNotEquals(baseSig, MealReview.daySignature(base.copy(dateLabel = "2026-11-06")))
        assertNotEquals(baseSig, MealReview.daySignature(base.copy(meals = listOf(meal(foods = listOf("米饭"))))))
        assertNotEquals(baseSig, MealReview.daySignature(base.copy(meals = listOf(meal(categories = listOf("主食"))))))
        assertNotEquals(baseSig, MealReview.daySignature(base.copy(waterMl = 301)))
    }

    @Test
    fun systemPromptIsNonEmptyAndSetsBoundaries() {
        val prompt = MealReview.systemPrompt()

        assertTrue(prompt.isNotBlank())
        assertTrue(prompt.contains("不做疾病诊断"))
        assertTrue(prompt.contains("不超过 120 字"))
    }

    @Test
    fun dayUserTextIncludesStructureSummaryAndSignatureSensitiveToIt() {
        val base = DayReviewInput("2026-11-05", listOf(meal()), structureSummary = "多样性 3 种，蔬菜偏少")
        val text = MealReview.dayUserText(base)

        assertTrue(text.contains("膳食结构评估：多样性 3 种"))
        assertNotEquals(
            MealReview.daySignature(base),
            MealReview.daySignature(base.copy(structureSummary = "多样性 2 种"))
        )
    }

    @Test
    fun partialDayTextNamesCurrentTimeAndFutureMeals() {
        val input = DayReviewInput(
            "2026-11-05",
            listOf(meal(mealType = "早餐", foods = listOf("牛奶"), categories = listOf("奶饮"))),
            nowMillis = at(12, 30)
        )

        val text = MealReview.dayUserText(input)

        assertTrue(text.contains("现在是 12:30（午餐），今天还没过完"))
        assertTrue(text.contains("还没到时间的餐次：午餐、晚餐（不要当成漏餐或没吃）"))
        assertTrue(text.contains("后面几顿（午餐、晚餐）怎么补"))
    }

    @Test
    fun signatureChangesAcrossDayPhasesButNotWithinOne() {
        val base = DayReviewInput("2026-11-05", listOf(meal()), nowMillis = at(12, 30))

        assertEquals(
            MealReview.daySignature(base),
            MealReview.daySignature(base.copy(nowMillis = at(12, 55)))
        )
        assertNotEquals(
            MealReview.daySignature(base),
            MealReview.daySignature(base.copy(nowMillis = at(15, 10)))
        )
    }

    @Test
    fun systemPromptCoversPartialDayAndMedicationTiming() {
        val prompt = MealReview.systemPrompt()

        assertTrue(prompt.contains("今天还没过完"))
        assertTrue(prompt.contains("不要重复提醒服药"))
    }

    @Test
    fun dayUserTextAndSignatureIncludeProfile() {
        val base = DayReviewInput("2026-11-05", listOf(meal()), profile = "人群：孕期；目标：控糖")
        val text = MealReview.dayUserText(base)
        assertTrue(text.contains("孕期"))
        assertTrue(text.contains("控糖"))
        val noProfile = DayReviewInput("2026-11-05", listOf(meal()))
        assertTrue(MealReview.daySignature(base) != MealReview.daySignature(noProfile))
    }
}
