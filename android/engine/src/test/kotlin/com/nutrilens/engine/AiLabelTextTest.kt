package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AiLabelTextTest {

    private fun row(k: String, n: String, v: String, u: String, nrv: String = "") = AiLabelText.Row(k, n, v, u, nrv)

    @Test
    fun visionRows_parseToSameNutrients() {
        // godiva 实测：AI 读出的营养表（本地 OCR 在这张双栏图上全错）
        val text = AiLabelText.nutritionText("每100克", listOf(
            row("energy", "能量", "2411", "kJ", "29"),
            row("protein", "蛋白质", "7.6", "g", "13"),
            row("fat", "脂肪", "39.5", "g", "66"),
            row("saturatedFat", "饱和脂肪", "21.0", "g", "105"),
            row("carb", "碳水化合物", "47.9", "g", "16"),
            row("sugar", "糖", "40.2", "g", ""),
            row("sodium", "钠", "85", "mg", "4")
        ))
        val r = Analyzer.analyze(LabelParser.parse(text))
        assertTrue(r.ok)
        assertEquals(2411.0, r.per100["energy"]!!, 0.5)
        assertEquals(39.5, r.per100["fat"]!!, 0.01)
        assertEquals(21.0, r.per100["saturatedFat"]!!, 0.01)
        assertEquals(40.2, r.per100["sugar"]!!, 0.01)
        assertEquals(85.0, r.per100["sodium"]!!, 0.5)
    }

    @Test
    fun perServingBasis_andChineseUnits() {
        val text = AiLabelText.nutritionText("每份(30克)", listOf(
            row("energy", "能量", "500", "千焦"),
            row("protein", "蛋白质", "3", "克"),
            row("sodium", "钠", "120", "毫克"),
            row("vitaminD", "维生素D", "2.5", "微克")
        ))
        assertTrue(text.contains("每份(30g)"), text)
        val r = Analyzer.analyze(LabelParser.parse(text))
        assertTrue(r.ok)
        assertEquals(10.0, r.per100["protein"]!!, 0.1)
        assertEquals(400.0, r.per100["sodium"]!!, 1.0)
    }

    @Test
    fun ingredientRaw_isParsed() {
        val raw = "白砂糖，可可脂，全脂乳粉，可液块，乳化剂（大豆磷脂），食用香精"
        val a = IngredientParser.parse(AiLabelText.ingredientText(raw))
        assertTrue(a.ok)
        assertEquals("白砂糖", a.items.first().text)
        assertEquals(6, a.items.size)
        assertEquals("warn", a.insights.level, "糖排第一只提醒适量")
    }

    @Test
    fun thousandsSeparators_areNotReadAsDecimals() {
        // 中文标签习惯写「钠 1,200mg」「能量 2,150kJ」；逗号是千分位，不能当小数点
        val text = AiLabelText.nutritionText("每100g", listOf(
            row("energy", "能量", "2,150", "kJ", "26"),
            row("sodium", "钠", "1,200", "mg", "60")
        ))
        val r = Analyzer.analyze(LabelParser.parse(text))
        assertTrue(r.ok)
        assertEquals(2150.0, r.per100["energy"]!!, 0.5)
        assertEquals(1200.0, r.per100["sodium"]!!, 0.5)
    }

    @Test
    fun emptyValues_skipped() {
        val text = AiLabelText.nutritionText("每100g", listOf(row("transFat", "反式脂肪", "", "g"), row("energy", "能量", "100", "kJ")))
        assertTrue(!text.contains("反式"))
    }
}
