package com.nutrilens.engine

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertFalse

/** 食品添加剂库与配料表解析测试。 */
class AdditiveTest {

    @Test
    fun searchByName() {
        val r = AdditiveLibrary.search("苯甲酸钠")
        assertTrue(r.any { it.id == "sodium-benzoate" }, "应能按名称检索苯甲酸钠")
    }

    @Test
    fun searchByInsAndCategory() {
        assertTrue(AdditiveLibrary.search("E951").any { it.id == "aspartame" }, "应能按 INS/E 编号检索")
        assertTrue(AdditiveLibrary.search("防腐剂").any { it.category.contains("防腐剂") }, "应能按功能类别检索")
    }

    @Test
    fun searchByCommonFood() {
        val r = AdditiveLibrary.search("饮料")
        assertTrue(r.isNotEmpty(), "应能按常见食品检索")
        assertTrue(r.any { it.commonFoods.any { f -> f.contains("饮料") } })
    }

    @Test
    fun parsePlainIngredientList() {
        val a = IngredientParser.parse("配料：水、白砂糖、柠檬酸、苯甲酸钠、食用香精")
        assertTrue(a.ok)
        assertEquals(5, a.items.size)
        assertEquals(setOf("citric-acid", "sodium-benzoate", "food-flavoring"), a.additives.map { it.id }.toSet())
        assertEquals("low", a.verdictLevel)
    }

    @Test
    fun parseAdditivesInsideParentheses() {
        val a = IngredientParser.parse("配料：饮用水、白砂糖、乳粉、食品添加剂（卡拉胶、单双甘油脂肪酸酯、安赛蜜）、食用香精")
        val ids = a.additives.map { it.id }.toSet()
        assertTrue(ids.containsAll(setOf("carrageenan", "mono-diglycerides", "acesulfame-k", "food-flavoring")), "括号内的多种添加剂都应命中: $ids")
        assertEquals("note", a.verdictLevel, "卡拉胶属于需要了解的项目")
    }

    @Test
    fun parseNitriteIsCaution() {
        val a = IngredientParser.parse("配料：猪肉、食用盐、白砂糖、亚硝酸钠、异抗坏血酸钠、谷氨酸钠")
        assertEquals("caution", a.verdictLevel, "亚硝酸钠应作为需要结合个人情况特别留意")
        assertTrue(a.additives.any { it.id == "sodium-nitrite" })
        assertTrue(a.additives.any { it.id == "sodium-erythorbate" })
    }

    @Test
    fun noAdditivesStillOk() {
        val a = IngredientParser.parse("配料：水、小麦粉、食用盐")
        assertTrue(a.ok)
        assertEquals(3, a.items.size)
        assertTrue(a.additives.isEmpty())
        assertEquals("unknown", a.verdictLevel)
    }

    @Test
    fun quickScoreDetectsIngredientText() {
        val score = IngredientParser.quickScore("配料：水、白砂糖、柠檬酸、苯甲酸钠、食用香精")
        assertTrue(score >= 5, "配料文本的快速评分应足够高: $score")
    }

    @Test
    fun longNamePriorityAvoidsFalseMatch() {
        val ids = AdditiveLibrary.findAllIn("亚硝酸钠").map { it.id }
        assertEquals(listOf("sodium-nitrite"), ids, "亚硝酸钠不应被硝酸钠误匹配")
        val ids2 = AdditiveLibrary.findAllIn("山梨酸钾").map { it.id }
        assertEquals(listOf("potassium-sorbate"), ids2)
    }

    // ---------- 真机多栏包装：配料与其它栏目被 OCR 拼在同一行（盒马甜菜根粉 / 复合姜黄粉实拍） ----------
    @Test
    fun multiColumnPackage_beet() {
        val t = """
            青海*甜菜根粉（固体饮料）
            配料只有甜菜根
            营养成分表 产品名称：青海甜菜根粉
            项目 每100克 NRV% 产品类型：蔬菜粉固体饮料 配料：甜菜根
            能量 1309干焦 16% 甜菜根汁含量100%
            蛋白质 12.0克 20% 执行标准：GB/T29602
        """.trimIndent()
        val a = IngredientParser.parse(t)
        assertTrue(a.ok)
        assertEquals(listOf("甜菜根"), a.items.map { it.text })
    }

    @Test
    fun missingColon_turmeric() {
        val t = """
            钙 571毫克 71%
            产品名称：复合姜黄粉
            产品类型：香辛料调味品
            配料姜黄（添加量46%），肉桂，姜，
            黑胡椒，肉豆蔻，丁香
            执行标准：Q/XHCH0005S
            净含量：90克（3克×30）
        """.trimIndent()
        val a = IngredientParser.parse(t)
        assertEquals(listOf("姜黄（添加量46%）", "肉桂", "姜", "黑胡椒", "肉豆蔻", "丁香"), a.items.map { it.text })
    }
}
