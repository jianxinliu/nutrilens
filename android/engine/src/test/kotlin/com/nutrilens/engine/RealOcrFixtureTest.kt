package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 真实包装照片的本地 OCR 文本（桌面端与 App 同款 det/rec 模型 + 同样的后处理，
 * rec 宽度动态、竖长框按邻列切分）。rows = 按行重组，cols = 按列重组；
 * App 用 plausibilityScore / quickScore 在两者中挑一个。期望值取自 AI 看图识别的结果。
 */
class RealOcrFixtureTest {
    private fun fx(n: String) = javaClass.getResource("/ocr/$n")!!.readText()

    /** 模拟 OnnxOcrEngine.chooseText 的营养表候选选择。 */
    private fun nutrition(img: String): ParsedLabel {
        val row = LabelParser.parse(fx("w2400_${img}_rows.txt"))
        val col = LabelParser.parse(fx("w2400_${img}_cols.txt"))
        return if (LabelParser.plausibilityScore(col) > LabelParser.plausibilityScore(row)) col else row
    }

    private fun ingredients(img: String): IngredientAnalysis {
        val row = fx("w2400_${img}_rows.txt"); val col = fx("w2400_${img}_cols.txt")
        return IngredientParser.parse(if (IngredientParser.quickScore(col) > IngredientParser.quickScore(row)) col else row)
    }

    private fun names(a: IngredientAnalysis) = a.items.map { it.text }

    @Test
    fun godiva_twoColumnTable_notMispaired() {
        val p = nutrition("godiva")
        assertEquals(2411.0, p.nutrients["energy"])
        assertEquals(8.5, p.nutrients["protein"])
        assertEquals(37.5, p.nutrients["fat"])
        assertEquals(51.7, p.nutrients["carb"])
        assertEquals(151.0, p.nutrients["sodium"])
        // 按列重组的候选（能量=8、碳水=2411、钠=8500）必须被判为不可信
        assertEquals(0, LabelParser.plausibilityScore(LabelParser.parse(fx("w2400_godiva_cols.txt"))))
    }

    @Test
    fun godiva_ingredients() {
        val n = names(ingredients("godiva"))
        assertEquals(15, n.size, n.toString())
        assertEquals("白砂糖", n.first())
        assertTrue("麦芽糊精" in n, n.toString()) // 跨行「麦芽 / 糊精」已接回
        assertTrue(n.none { it == "食用" || it == "盐" }, n.toString())
    }

    @Test
    fun mooncake_sugarAndSodium_fromMergedNameColumn() {
        val p = nutrition("mooncake")
        assertEquals(1384.0, p.nutrients["energy"])
        assertEquals(2.8, p.nutrients["saturatedFat"])
        assertEquals(62.7, p.nutrients["carb"])
        assertEquals(31.5, p.nutrients["sugar"])
        assertEquals(80.0, p.nutrients["sodium"])
    }

    @Test
    fun mooncake_longIngredientLines() {
        val a = ingredients("mooncake")
        val n = names(a)
        assertTrue(n.size >= 20, n.toString())
        assertTrue("食用小麦淀粉" in n, n.toString())
        assertTrue("山梨酸钾" in n && "柠檬酸" in n && "食用香精" in n, n.toString())
        assertTrue(n.none { it.contains("水果馅") || it.contains("致敏") }, n.toString())
        assertTrue(a.additives.any { it.name.contains("山梨酸") }, a.additives.toString())
    }

    @Test
    fun tuna_ingredientBlockStopsAtNote() {
        val p = nutrition("tuna")
        assertEquals(2150.0, p.nutrients["energy"]); assertEquals(804.0, p.nutrients["sodium"]); assertEquals(23.9, p.nutrients["sugar"])
        val n = names(ingredients("tuna"))
        assertEquals("小麦粉", n.first())
        assertEquals("碳酸氢钠", n.last())
        assertTrue("干贝复合调味料" in n, n.toString())
        assertTrue(n.none { it.contains("过敏") || it.contains("花生") || it == "料" || it == "碳" }, n.toString())
    }

    @Test
    fun bread_wrappedWordsJoined() {
        val n = names(ingredients("bread"))
        assertEquals(listOf("小麦粉", "水", "酸面团", "酵母", "特级初榨橄榄油1.34%", "食用盐", "小麦麦芽粉（实际以包装信息为准）"), n)
        assertEquals(497.0, nutrition("bread").nutrients["sodium"])
    }

    @Test
    fun shrimp_nutritionOnly() {
        val p = nutrition("shrimp")
        assertEquals(281.0, p.nutrients["energy"]); assertEquals(230.0, p.nutrients["sodium"]); assertEquals(0.0, p.nutrients["carb"])
        assertFalse(ingredients("shrimp").ok)
    }

    @Test
    fun hema_noRegression() {
        assertEquals(9, nutrition("beet").nutrients.size)
        assertTrue(nutrition("turmeric").nutrients.size >= 10)
        assertTrue(nutrition("kale").nutrients.size >= 10)
        assertTrue(nutrition("cocoa").nutrients.size >= 10)
        assertEquals(10.0, nutrition("turmeric").nutrients["sodium"])
        assertEquals(22.0, nutrition("cocoa").nutrients["sodium"])
        assertEquals(listOf("甜菜根"), names(ingredients("beet")))
        assertEquals(6, names(ingredients("turmeric")).size)
        assertEquals(listOf("羽衣甘蓝"), names(ingredients("kale")))
        assertEquals(listOf("可可豆"), names(ingredients("cocoa")))
    }
}
