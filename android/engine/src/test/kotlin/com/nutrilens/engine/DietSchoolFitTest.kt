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
    fun `schools list only contains selectable daily patterns`() {
        assertEquals(11, DietSchoolFit.schools().size)
        assertTrue(DietSchoolFit.schools().all { it.kind == AdvisorTopicKind.DIET_SCHOOL })
    }

    @Test
    fun `schools list excludes one-off guidance entries`() {
        val ids = DietSchoolFit.schools().map { it.id }.toSet()
        assertTrue(ids.isNotEmpty())
        assertTrue("pregnancy_diet" !in ids)
        assertTrue("glp1_diet_notes" !in ids)
        assertTrue("flexitarian_detail" !in ids)
        // 这些说明条目仍可按 id 解析出来用于展示
        assertEquals("pregnancy_diet", DietSchoolFit.schoolOrDefault("pregnancy_diet").id)
        // 但持久化值会被归一为默认模式
        assertEquals("mediterranean", DietSchoolFit.resolveId("pregnancy_diet"))
        assertEquals("mediterranean", DietSchoolFit.resolveId("flexitarian_detail"))
    }

    @Test
    fun `every selectable school has dedicated rules`() {
        val meals = listOf(
            meal("午餐", "米饭" to "主食", "香肠" to "蛋白质", "酸菜" to "蔬菜")
        )
        DietSchoolFit.schools().forEach { school ->
            val r = DietSchoolFit.analyzeDay(school.id, meals)
            assertTrue(
                r.gaps.none { it.id == "generic_scope" },
                "流派 ${school.id} 落到了通用兜底规则"
            )
            assertTrue(r.notes.none { it.contains("暂无专属对照规则") }, "流派 ${school.id} 缺少专属规则说明")
        }
    }

    @Test
    fun `unknown school id falls back to neutral generic rules`() {
        // 未知 id 归一为默认模式
        assertEquals("mediterranean", DietSchoolFit.analyzeDay("no_such_school", listOf(meal("午餐", "米饭" to "主食"))).schoolId)

        // 知识库新增了条目但还没写专属规则时：中性兜底，不借用其他流派的标准
        val experimental = AdvisorKnowledgeEntry(
            id = "experimental_pattern",
            kind = AdvisorTopicKind.DIET_SCHOOL,
            title = "实验性模式",
            summary = "仅用于测试兜底路径"
        )
        val r = DietSchoolFit.analyzeDayFor(experimental, listOf(meal("午餐", "米饭" to "主食")))
        assertEquals("experimental_pattern", r.schoolId)
        assertTrue(r.gaps.any { it.id == "generic_scope" && it.status == DietStatus.INFO })
        assertTrue(r.gaps.none { it.id == "plant_fat_or_fish" }, "不应回落到地中海规则")
        assertTrue(r.notes.any { it.contains("暂无专属对照规则") })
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
