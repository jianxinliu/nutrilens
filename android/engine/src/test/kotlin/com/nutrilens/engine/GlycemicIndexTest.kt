package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GlycemicIndexTest {

    // ---- 分级 ----

    @Test
    fun `grade boundaries follow cnss 018`() {
        assertEquals(GlycemicGrade.LOW, GlycemicGrade.of(55.0))
        assertEquals(GlycemicGrade.MEDIUM, GlycemicGrade.of(55.1))
        assertEquals(GlycemicGrade.MEDIUM, GlycemicGrade.of(70.0))
        assertEquals(GlycemicGrade.HIGH, GlycemicGrade.of(70.1))
        assertEquals(GlycemicGrade.LOW, GlycemicGrade.of(1.0))
    }

    // ---- 名称匹配 ----

    @Test
    fun `find prefers precise dish over generic staple`() {
        assertEquals(37.0, GlycemicIndex.find("米饭+鱼")?.gi)
        assertEquals(90.0, GlycemicIndex.find("一碗白米饭")?.gi)
        assertEquals(87.0, GlycemicIndex.find("土豆泥")?.gi)
        assertEquals(66.0, GlycemicIndex.find("土豆")?.gi)
        assertEquals(77.0, GlycemicIndex.find("蒸红薯")?.gi)
    }

    @Test
    fun `find returns null instead of guessing`() {
        assertNull(GlycemicIndex.find("八宝粥"))
        assertNull(GlycemicIndex.find("不知道是什么"))
        assertNull(GlycemicIndex.find(""))
    }

    @Test
    fun `search matches name alias category and note`() {
        assertTrue(GlycemicIndex.search("土豆").any { it.id == "potato_boiled" })
        assertTrue(GlycemicIndex.search("水果").all { it.category == GlycemicIndex.CATEGORY_FRUIT })
        assertTrue(GlycemicIndex.search("糙米").any { it.id == "rice_brown" })
        val all = GlycemicIndex.search("")
        assertEquals(GlycemicIndex.entries.size, all.size)
        assertEquals(GlycemicIndex.sortForDisplay(GlycemicIndex.entries), all)
        // 常用食物排在前面：白米饭比黑米饭更常查。
        assertTrue(
            all.indexOfFirst { it.id == "rice_japonica" } <
                all.indexOfFirst { it.id == "rice_black" }
        )
    }

    // ---- 表结构 ----

    @Test
    fun `entries have unique ids and valid categories`() {
        val ids = GlycemicIndex.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(GlycemicIndex.entries.isNotEmpty())
        assertTrue(GlycemicIndex.entries.all { it.gi > 0.0 && it.gi <= 110.0 })
        assertTrue(GlycemicIndex.entries.all { it.category in GlycemicIndex.categories })
        assertNotNull(GlycemicIndex.byId("rice_japonica"))
    }

    @Test
    fun `formatGi keeps one decimal only when needed`() {
        assertEquals("90", GlycemicIndex.formatGi(90.0))
        assertEquals("27.6", GlycemicIndex.formatGi(27.6))
    }

    // ---- 升糖倾向规则 ----

    private fun meal(vararg foods: Pair<String, String>, cooking: String? = null) =
        DietMeal("午餐", 0L, foods.map { DietFood(it.first, it.second, cooking = cooking) })

    @Test
    fun `empty day is info without findings`() {
        val f = GlycemicRules.assess(emptyList())
        assertEquals(DietStatus.INFO, f.status)
        assertTrue(f.detail.contains("还没有记录"))
    }

    @Test
    fun `sugary drink alone is info even with low gi`() {
        val f = GlycemicRules.assess(listOf(meal("可乐" to "饮料")))
        assertEquals(DietStatus.INFO, f.status)
        assertTrue(f.detail.contains("升糖负担"))
    }

    @Test
    fun `deep fried high gi staple is warn and mentions cooking`() {
        val f = GlycemicRules.assess(listOf(meal("大米饭" to "主食", "馒头" to "主食", cooking = CookingMethod.DEEP_FRIED.key)))
        assertEquals(DietStatus.WARN, f.status)
        assertTrue(f.detail.contains("油炸"))
    }
}

class GlycemicAdviceTest {

    @Test
    fun `advice follows category and grade`() {
        val rice = GlycemicIndex.byId("rice_japonica")!!
        assertTrue(GlycemicAdvice.swap(rice).contains("糙米"))

        val melon = GlycemicIndex.byId("watermelon")!!
        assertTrue(GlycemicAdvice.swap(melon).contains("份量") || GlycemicAdvice.swap(melon).contains("少吃"))

        val cola = GlycemicIndex.byId("cola")!!
        assertTrue(GlycemicAdvice.swap(cola).contains("水"))

        val tofu = GlycemicIndex.byId("tofu")!!
        assertTrue(GlycemicAdvice.swap(tofu).contains("总量"))
    }

    @Test
    fun `display sort keeps popular foods first and gi ascending within group`() {
        val grains = GlycemicIndex.byCategory(GlycemicIndex.CATEGORY_GRAIN)
        // 最常查的四种主食排在最前，这一层内部按 GI 升序。
        assertEquals(
            listOf("noodle_thin", "congee_rice", "mantou", "rice_japonica"),
            grains.take(4).map { it.id }
        )
        // 没有常用度加权的条目，按 GI 升序排列。
        val popular = setOf(
            "rice_japonica", "mantou", "congee_rice", "noodle_thin", "rice_indica",
            "bread_white", "bread_whole", "oats_porridge", "rice_glutinous",
            "noodle_dried", "corn_sweet", "soda_cracker"
        )
        val rest = grains.filterNot { it.id in popular }.map { it.gi }
        assertEquals(rest.sorted(), rest)
    }

    @Test
    fun `extras are merged and shadow duplicate names`() {
        val extra = GlycemicFood(
            id = "ai_changfen",
            name = "肠粉",
            category = GlycemicIndex.CATEGORY_GRAIN,
            gi = 78.0,
            note = "米浆蒸制",
            source = "AI 联网补充"
        )
        val clash = GlycemicFood(
            id = "ai_rice_clash",
            name = "米饭",
            category = GlycemicIndex.CATEGORY_GRAIN,
            gi = 1.0,
            source = "AI 联网补充"
        )
        try {
            GlycemicIndex.setExtras(listOf(extra, clash))
            assertEquals(78.0, GlycemicIndex.find("半份肠粉")?.gi ?: 0.0, 0.001)
            assertEquals("AI 联网补充", GlycemicIndex.find("肠粉")?.source)
            // 与内置同名时以内置为准，避免两套数值互相打架
            assertEquals(90.0, GlycemicIndex.find("米饭")?.gi ?: 0.0, 0.001)
            assertTrue(GlycemicIndex.search("肠粉").isNotEmpty())
        } finally {
            GlycemicIndex.setExtras(emptyList())
        }
        assertNull(GlycemicIndex.find("肠粉"))
    }
}
