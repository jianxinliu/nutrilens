package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DietSchoolFitTest {

    private fun meal(type: String, vararg foods: Pair<String, String>, at: Long = BASE) =
        DietMeal(type, at, foods.map { DietFood(it.first, it.second) })

    @Test
    fun `default school is mediterranean`() {
        assertEquals("mediterranean", DietSchoolFit.resolveId(null))
        assertEquals("mediterranean", DietSchoolFit.resolveId(""))
        assertEquals("mediterranean", DietSchoolFit.resolveId("no_such"))
        assertEquals("dash", DietSchoolFit.resolveId("dash"))
    }

    @Test
    fun `schools list matches knowledge DIET_SCHOOL count`() {
        assertEquals(14, DietSchoolFit.schools().size)
        assertTrue(DietSchoolFit.schools().all { it.kind == AdvisorTopicKind.DIET_SCHOOL })
    }

    @Test
    fun `empty day only info gap`() {
        val r = DietSchoolFit.analyzeDay("mediterranean", emptyList())
        assertEquals("mediterranean", r.schoolId)
        assertTrue(r.gaps.all { it.status == DietStatus.INFO })
        assertTrue(r.notes.any { it.contains("菜籽油") || it.contains("本土化") })
    }

    @Test
    fun `mediterranean warns without veg and soft-hints fish or nuts`() {
        val poor = DietSchoolFit.analyzeDay(
            "mediterranean",
            listOf(meal("午餐", "米饭" to "主食", "香肠" to "蛋白质"))
        )
        assertTrue(poor.gaps.any { it.id == "veg" && it.status == DietStatus.WARN })
        assertTrue(poor.gaps.any { it.id == "processed_meat" && it.status == DietStatus.WARN })

        val better = DietSchoolFit.analyzeDay(
            "mediterranean",
            listOf(meal("午餐", "糙米饭" to "主食", "清炒菠菜" to "蔬菜", "清蒸鲈鱼" to "蛋白质"))
        )
        assertTrue(better.gaps.none { it.id == "veg" && it.status == DietStatus.WARN })
        assertTrue(better.gaps.none { it.id == "plant_fat_or_fish" && it.status != DietStatus.GOOD })
    }

    @Test
    fun `dash warns on pickled foods`() {
        val r = DietSchoolFit.analyzeDay(
            "dash",
            listOf(meal("午餐", "米饭" to "主食", "酸菜" to "蔬菜"))
        )
        assertTrue(r.gaps.any { it.id == "salt" && it.status == DietStatus.WARN })
    }

    @Test
    fun `intermittent fasting looks at eating window`() {
        val longWindow = DietSchoolFit.analyzeDay(
            "intermittent_fasting",
            listOf(
                meal("早餐", "鸡蛋" to "蛋白质", at = BASE),
                meal("夜宵", "饼干" to "零食甜点", at = BASE + 14 * 3_600_000L)
            )
        )
        assertTrue(longWindow.gaps.any { it.id == "window" && it.status == DietStatus.WARN })
    }

    @Test
    fun `localization note mentions domestic oil substitutes for mediterranean`() {
        val note = DietSchoolFit.localizationNote("mediterranean")
        assertTrue(note.contains("菜籽油") || note.contains("茶油"))
    }

    companion object {
        // 2024-01-01 12:00 CST roughly; hour checks use device default TZ in production,
        // tests only need stable ordering / span.
        private const val BASE = 1704081600000L
    }
}
