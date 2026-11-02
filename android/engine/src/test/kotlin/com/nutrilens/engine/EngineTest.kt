package com.nutrilens.engine

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertFalse
import kotlin.math.abs

/**
 * 引擎单元测试：与 nutriscan/tests/run-tests.mjs 的 17 条断言一一对应。
 * 纯 JVM，可直接 `kotlinc` + JUnit Console Launcher 运行，无需 Android。
 */
class EngineTest {

    private fun approx(a: Double, b: Double, tol: Double = 0.11): Boolean = abs(a - b) <= tol

    // ---------- 用例 1：标准 per100g 中文标签 ----------
    private val L1 = """
        营养成分表
        项目 每100g NRV%
        能量 1234kJ 15%
        蛋白质 8.0g 13%
        脂肪 20.0g 33%
        碳水化合物 50.0g 17%
        糖 15.0g
        膳食纤维 3.0g 12%
        钠 800mg 40%
    """.trimIndent()

    @Test
    fun case1_basisIsPer100g() {
        assertEquals("per100g", LabelParser.parseNutritionLabel(L1).basis)
    }

    @Test
    fun case1_parsesKeyNutrients() {
        val p = LabelParser.parseNutritionLabel(L1)
        assertEquals(1234.0, p.nutrients["energy"]!!, 0.001)
        assertEquals(8.0, p.nutrients["protein"]!!, 0.001)
        assertEquals(20.0, p.nutrients["fat"]!!, 0.001)
        assertEquals(50.0, p.nutrients["carb"]!!, 0.001)
        assertEquals(15.0, p.nutrients["sugar"]!!, 0.001)
        assertEquals(3.0, p.nutrients["fiber"]!!, 0.001)
        assertEquals(800.0, p.nutrients["sodium"]!!, 0.001)
    }

    @Test
    fun case1_sodiumUnitIsMg() {
        val p = LabelParser.parseNutritionLabel(L1)
        assertEquals("mg", p.rows.first { it.key == "sodium" }.unit)
    }

    @Test
    fun case1_fatEnergyRatioHigh() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        val fat = a.ratioChecks.firstOrNull { it.key == "fat" }
        assertNotNull(fat, "无脂肪检查")
        assertFalse(fat!!.ok, "脂肪应判为不合理")
        assertTrue(fat.percent > 55 && fat.percent < 65, "脂肪供能比异常: ${fat.percent}")
    }

    @Test
    fun case1_proteinRatioOk() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        assertTrue(a.ratioChecks.first { it.key == "protein" }.ok, "蛋白质应合理")
    }

    @Test
    fun case1_sodiumWarning() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        assertTrue(a.warnings.any { it.key == "sodium" }, "缺少钠警示")
    }

    @Test
    fun case1_sugarWarning() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        assertTrue(a.warnings.any { it.key == "sugar" }, "缺少糖警示")
    }

    @Test
    fun case1_dailyLimitBoundedBySodium() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        assertEquals("sodium", a.dailyLimit.binding!!.key)
        assertTrue(approx(a.dailyLimit.maxGrams!!, 250.0, 2.0), "maxGrams=${a.dailyLimit.maxGrams}")
    }

    @Test
    fun case1_verdictBad() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
        assertEquals("bad", a.verdict.level)
    }

    // ---------- 用例 2：kcal 能量换算 + 每份 ----------
    private val L2 = """
        Nutrition Facts
        Serving Size 30g
        Energy 200kcal
        Protein 5g
        Fat 10g
        Carbohydrate 20g
        Sugars 8g
        Sodium 0.2g
    """.trimIndent()

    @Test
    fun case2_perServing30g() {
        val p = LabelParser.parseNutritionLabel(L2)
        assertEquals("perServing", p.basis)
        assertEquals(30.0, p.servingSize!!, 0.001)
    }

    @Test
    fun case2_kcalToKJ() {
        val p = LabelParser.parseNutritionLabel(L2)
        assertTrue(approx(p.nutrients["energy"]!!, 836.8, 0.5), "energy=${p.nutrients["energy"]}")
    }

    @Test
    fun case2_sodiumGramsToMg() {
        val p = LabelParser.parseNutritionLabel(L2)
        assertTrue(approx(p.nutrients["sodium"]!!, 200.0, 0.5), "sodium=${p.nutrients["sodium"]}")
    }

    @Test
    fun case2_normalizePerServingTo100g() {
        val p = LabelParser.parseNutritionLabel(L2)
        val n = Analyzer.normalizePer100(p)
        assertTrue(approx(n.per100["protein"]!!, 16.67, 0.1), "protein/100g=${n.per100["protein"]}")
        assertTrue(n.normalizable)
    }

    // ---------- 用例 3：OCR 粘连、无 NRV 列 ----------
    private val L3 = "营养成分表 项目 每100克 能量 1800千焦 蛋白质 6.5克 脂肪 12克 碳水化合物 60克 钠 450毫克"

    @Test
    fun case3_parsesFourPlusNutrients() {
        val p = LabelParser.parseNutritionLabel(L3)
        assertTrue(p.nutrients.size >= 4, "nutrients=${p.nutrients}")
    }

    @Test
    fun case3_energyInKJ() {
        val p = LabelParser.parseNutritionLabel(L3)
        assertTrue(approx(p.nutrients["energy"]!!, 1800.0, 1.0))
    }

    // ---------- 用例 4：饱和脂肪不被普通脂肪误吃 ----------
    private val L4 = """
        能量 900kJ
        蛋白质 3g
        脂肪 5g
        -饱和脂肪 3g
        碳水化合物 10g
        钠 100mg
    """.trimIndent()

    @Test
    fun case4_saturatedFatIndependent() {
        val p = LabelParser.parseNutritionLabel(L4)
        assertEquals(5.0, p.nutrients["fat"]!!, 0.001)
        assertEquals(3.0, p.nutrients["saturatedFat"]!!, 0.001)
    }

    // ---------- 用例 5：健康食品无警告 ----------
    private val L5 = """
        能量 400kJ
        蛋白质 3g
        脂肪 1g
        碳水化合物 15g
        膳食纤维 5g
        钠 50mg
    """.trimIndent()

    @Test
    fun case5_noBadWarnings() {
        val a = Analyzer.analyze(LabelParser.parseNutritionLabel(L5))
        assertTrue(a.warnings.none { it.severity == Severity.BAD }, "不应有 bad 级警示")
    }

    // ---------- 用例 6：数值与名称被 OCR 拆到相邻两行（表格单元格换行） ----------
    private val L6 = """
        营养成分表
        每100克 NRV%
        项目 22%
        能量 1840千焦 11%
        蛋白质 6.5克 20%
        脂肪 12.0克 25%
        饱和脂肪 5.0克 18%
        碳水化合物 55.0克 22%
        糖 22.0克 12%
        膳食纤维 3.0克 30%
        600毫克
        钠
    """.trimIndent()

    @Test
    fun case6_valueOnPrevLine() {
        val p = LabelParser.parseNutritionLabel(L6)
        assertEquals("per100g", p.basis)
        assertEquals(1840.0, p.nutrients["energy"]!!, 0.001)
        assertEquals(22.0, p.nutrients["sugar"]!!, 0.001)
        assertEquals(55.0, p.nutrients["carb"]!!, 0.001)
        // 钠的名称与数值被拆成相邻两行，应通过邻行兜底解析出 600mg
        assertEquals(600.0, p.nutrients["sodium"]!!, 0.001)
    }

    // ---------- 用例：真机 OCR 形近字（千焦→干焦、毫克→亳克），来自盒马生可可粉实拍 ----------
    @Test
    fun ocrConfusion_ganJiao() {
        val t = """
            营养成分表
            项目 每100克 NRV%
            能量 1484干焦 18%
            蛋白质 21.9克 36%
            脂肪 17.2克 29%
            碳水化合物 9.1克 3%
            膳食纤维 40.1克 160%
            钠 22亳克 1%
        """.trimIndent()
        val p = LabelParser.parse(t)
        assertEquals(1484.0, p.nutrients["energy"]!!, 0.01)
        assertEquals(22.0, p.nutrients["sodium"]!!, 0.01)
        assertFalse(p.rows.first { it.key == "energy" }.assumedUnit)
    }
}
