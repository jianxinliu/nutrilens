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

    // ---------- 配料本身的判断 ----------
    @Test
    fun judge_sugarFirstIsWarnNotReject() {
        val a = IngredientParser.parse("配料：白砂糖、小麦粉、氢化植物油、全脂乳粉、鸡蛋、食用盐、碳酸氢钠")
        val i = a.insights
        assertEquals("warn", i.level, "糖排第一只提醒适量，不直接判为有害")
        assertTrue(i.flags.any { it.level == "warn" && it.title.contains("糖是第一位配料") })
        assertTrue(i.sugarSources.contains("白砂糖"))
        assertTrue(i.transFatRisk.contains("氢化植物油"))
        assertTrue(i.allergens.keys.containsAll(setOf("含麸质谷物", "乳及乳制品", "蛋类")), "${i.allergens}")
    }

    @Test
    fun judge_simpleIsGood() {
        val i = IngredientParser.parse("配料：甜菜根").insights
        assertEquals("good", i.level)
        assertTrue(i.flags.first().title.contains("配料简单"))
        assertTrue(i.allergens.isEmpty())
    }

    @Test
    fun judge_sweetenerNotSugar() {
        val i = IngredientParser.parse("配料：水、赤藓糖醇、三氯蔗糖、柠檬酸、乳酸钙、食用香精").insights
        assertTrue(i.sugarSources.isEmpty(), "糖醇/三氯蔗糖不是添加糖: ${i.sugarSources}")
        assertTrue(i.sweeteners.containsAll(listOf("赤藓糖醇", "三氯蔗糖")))
        assertFalse(i.allergens.containsKey("乳及乳制品"), "乳酸钙不是乳制品")
    }

    @Test
    fun judge_multipleSugars() {
        val i = IngredientParser.parse("配料：水、牛奶、白砂糖、果葡糖浆、可可粉、卡拉胶").insights
        assertEquals(listOf("白砂糖", "果葡糖浆"), i.sugarSources)
        assertTrue(i.flags.any { it.level == "warn" && it.title.contains("2 种添加糖") })
        assertFalse(i.allergens.containsKey("大豆"))
    }

    @Test
    fun judge_milkSugarIsNotAddedSugar() {
        val i = IngredientParser.parse("配料：生牛乳、乳粉、白砂糖、乳清蛋白粉").insights
        assertEquals(listOf("白砂糖"), i.sugarSources, "牛奶里的乳糖不是添加糖")
    }

    @Test
    fun judge_nutsFatIsNaturalNotWarned() {
        val i = IngredientParser.parse("配料：花生、核桃仁、腰果、食用盐").insights
        assertTrue(i.flags.none { it.level == "warn" && it.title.contains("油脂") }, i.flags.toString())
        assertTrue(i.flags.any { it.title.contains("天然食材") })
    }

    @Test
    fun judge_100PercentCocoaIsGood() {
        val i = IngredientParser.parse("配料：可可液块、可可脂、白砂糖、大豆磷脂").insights
        assertTrue(i.level != "bad")
    }

    @Test
    fun judge_partiallyHydrogenatedIsBad() {
        val i = IngredientParser.parse("配料：小麦粉、部分氢化植物油、白砂糖、食用盐").insights
        assertEquals("bad", i.level)
        assertTrue(i.flags.any { it.level == "bad" && it.title.contains("部分氢化") })
    }

    @Test
    fun judge_niacinamideOrDefaultAdditiveNotAlarming() {
        val i = IngredientParser.parse("配料：水、白砂糖、柠檬酸、柠檬酸钠、维生素C、食用香精").insights
        assertTrue(i.flags.none { it.level == "bad" }, i.flags.toString())
        assertTrue(i.level != "bad")
    }

    @Test
    fun judge_saltCondimentReminderIsNotRejection() {
        val i = IngredientParser.parse("配料：水、大豆、小麦粉、食用盐").insights
        assertTrue(i.level != "bad")
    }

    private fun fixture(name: String): String =
        javaClass.getResource("/ocr/$name")!!.readText()

    /** 真机 OCR 原文（盒马姜黄粉），配料标题漏了冒号。 */
    @Test
    fun realOcr_turmeric() {
        val a = IngredientParser.parse(fixture("ing_turmeric.txt"))
        assertEquals(listOf("姜黄（添加量46%）", "肉桂", "姜", "黑胡椒", "肉豆蔻", "丁香"), a.items.map { it.text })
    }

    /** 真机 OCR 原文（羽衣甘蓝粉）。 */
    @Test
    fun realOcr_kale() {
        val a = IngredientParser.parse(fixture("ing_kale.txt"))
        assertEquals(listOf("羽衣甘蓝"), a.items.map { it.text })
    }

    /** 真机 OCR 原文（可可粉），「配」和「料：可可豆」被拆成两行；以前把整张包装 82 行都当成配料。 */
    @Test
    fun realOcr_cocoa_splitHeader() {
        val a = IngredientParser.parse(fixture("ing_cocoa.txt"))
        assertEquals(listOf("可可豆"), a.items.map { it.text })
    }

    /** 整张包装文字里没有「配料」标题时，不能把产品名、地址等当成配料。 */
    @Test
    fun noHeader_wholePackage_isNotOk() {
        val t = "天然生可可粉\n营养成分表\n能量 1484千焦\n生产商：某某公司\n地址：江苏\n净含量：100克\n保质期：18个月"
        assertEquals(false, IngredientParser.parse(t).ok)
    }

    /** 手动粘贴、没有标题的短配料表仍然能用。 */
    @Test
    fun noHeader_shortPasted_isOk() {
        val a = IngredientParser.parse("水、白砂糖、柠檬酸")
        assertEquals(listOf("水", "白砂糖", "柠檬酸"), a.items.map { it.text })
    }
}
