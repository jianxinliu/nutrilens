package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * GB 28050 强制标示项（能量、蛋白质、脂肪、碳水化合物、钠）覆盖率对综合判定的影响。
 * 核心约束：缺 2 项及以上时不能给健康结论；只缺 1 项时结论需标明基于部分数据。
 */
class CoreCoverageTest {

    private fun analyze(text: String) = Analyzer.analyze(LabelParser.parse(text))

    @Test
    fun missingCoreNutrients_keepsGbOrder() {
        val missing = Analyzer.missingCoreNutrients(mapOf("protein" to 8.0))
        assertEquals(listOf("能量", "脂肪", "碳水化合物", "钠"), missing)
    }

    @Test
    fun onlyOneRowRead_noHealthVerdict() {
        val a = analyze(
            """
            营养成分表
            项目 每100g NRV%
            蛋白质 8.0g 13%
            """.trimIndent()
        )
        assertEquals("unknown", a.verdict.level)
        assertEquals("信息不完整", a.verdict.title)
        assertEquals(4, a.verdict.missingCore.size, a.verdict.missingCore.toString())
        assertTrue(a.verdict.missingCore.contains("能量"), a.verdict.toString())
        assertTrue(a.verdict.summary.contains("标签可能没读全"), a.verdict.summary)
        assertTrue(a.verdict.summary.contains("重拍或手动输入"), a.verdict.summary)
        assertFalse(a.verdict.summary.contains("比较均衡"), a.verdict.summary)
    }

    @Test
    fun missingOneCoreItem_keepsVerdictButMarksPartial() {
        // 缺钠：其余 4 项齐全且数值温和，按原规则应为 good，但必须标明基于部分数据。
        val a = analyze(
            """
            营养成分表
            项目 每100g NRV%
            能量 800kJ 10%
            蛋白质 5.0g 8%
            脂肪 2.0g 3%
            碳水化合物 20.0g 7%
            """.trimIndent()
        )
        assertEquals(listOf("钠"), a.verdict.missingCore)
        assertTrue(a.verdict.partial)
        assertEquals("good", a.verdict.level)
        assertTrue(a.verdict.summary.contains("基于部分数据"), a.verdict.summary)
        assertTrue(a.verdict.summary.contains("钠"), a.verdict.summary)
    }

    @Test
    fun missingTwoCoreItems_noHealthVerdict() {
        // 缺蛋白质与钠：即使剩下的指标都正常，也不能判为「比较均衡」。
        val a = analyze(
            """
            营养成分表
            项目 每100g NRV%
            能量 900kJ 11%
            脂肪 3.0g 5%
            碳水化合物 25.0g 8%
            """.trimIndent()
        )
        assertEquals("unknown", a.verdict.level)
        assertEquals("信息不完整", a.verdict.title)
        assertEquals(listOf("蛋白质", "钠"), a.verdict.missingCore)
        assertTrue(a.verdict.summary.contains("蛋白质"), a.verdict.summary)
        assertTrue(a.verdict.summary.contains("钠"), a.verdict.summary)
        assertFalse(a.verdict.partial, "缺 2 项不给部分数据结论")
    }

    @Test
    fun allFiveCoreItems_existingVerdictUnchanged() {
        val a = analyze(
            """
            营养成分表
            项目 每100g NRV%
            能量 400kJ 5%
            蛋白质 3.0g 5%
            脂肪 1.0g 2%
            碳水化合物 15.0g 5%
            钠 50mg 3%
            """.trimIndent()
        )
        assertEquals(emptyList<String>(), a.verdict.missingCore)
        assertFalse(a.verdict.partial)
        assertEquals("good", a.verdict.level)
        assertEquals("比较均衡 ✅", a.verdict.title)
        assertFalse(a.verdict.summary.contains("基于部分数据"), a.verdict.summary)
    }

    @Test
    fun nothingRead_reportsUnableToEvaluate() {
        val a = analyze("配料：小麦粉、食用盐")
        assertEquals("unknown", a.verdict.level)
        assertEquals("无法评估", a.verdict.title)
        assertEquals(5, a.verdict.missingCore.size, a.verdict.missingCore.toString())
        assertTrue(a.verdict.summary.contains("未识别到有效营养数据"), a.verdict.summary)
    }
}
