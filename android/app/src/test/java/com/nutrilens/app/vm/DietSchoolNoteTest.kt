package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DietSchoolNoteTest {

    private fun meal(id: Long, type: String, foods: List<MealFoodEntry>) = MealEntity(
        id = id,
        eatenAt = id,
        mealType = type,
        itemsJson = MealItemsCodec.encode(foods, ""),
        source = "ai",
        createdAt = id
    )

    @Test
    fun emptyDaySaysCannotCompareInsteadOfNoGaps() {
        val line = DietSchoolNote.gapLine(emptyList(), DietSchoolNote.fit("mediterranean", emptyList(), 0))
        assertTrue(line.contains("还没有餐食记录"))
        assertTrue(line.contains("无法对照"))
    }

    @Test
    fun recordedDayWithoutWarningsReportsNoStructuralGap() {
        val meals = listOf(
            meal(1, "午餐", listOf(MealFoodEntry("糙米饭", "主食"), MealFoodEntry("清炒菠菜", "蔬菜"), MealFoodEntry("清蒸鲈鱼", "蛋白质")))
        )
        val line = DietSchoolNote.gapLine(meals, DietSchoolNote.fit("mediterranean", meals, 1500))
        assertEquals("暂无明显结构缺口", line)
    }

    @Test
    fun recordedDayWithWarningsListsThem() {
        val meals = listOf(meal(1, "午餐", listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("香肠", "蛋白质"))))
        val line = DietSchoolNote.gapLine(meals, DietSchoolNote.fit("mediterranean", meals, 1500))
        assertTrue(line.contains("蔬菜"))
        assertTrue(line.contains("加工肉"))
    }
}
