package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MemoryTest {

    private val now = System.currentTimeMillis()

    private fun entry(
        id: Long,
        content: String,
        category: String = MemoryCategory.HEALTH,
        lastSeenAt: Long = now,
        mentions: Int = 1
    ) = MemoryEntry(
        id = id,
        category = category,
        content = content,
        firstSeenAt = lastSeenAt,
        lastSeenAt = lastSeenAt,
        mentions = mentions
    )

    // ---------------- MemoryCategory ----------------

    @Test
    fun category_allAndLabelAndValidity() {
        assertEquals(9, MemoryCategory.all.size)
        assertEquals(
            listOf(
                MemoryCategory.PROFILE, MemoryCategory.HEALTH, MemoryCategory.GOAL, MemoryCategory.KNOWLEDGE,
                MemoryCategory.ALLERGY, MemoryCategory.STAGE, MemoryCategory.DIET, MemoryCategory.LOG, MemoryCategory.FAMILY
            ),
            MemoryCategory.all
        )
        assertEquals("个人信息", MemoryCategory.label(MemoryCategory.PROFILE))
        assertEquals("健康状况", MemoryCategory.label(MemoryCategory.HEALTH))
        assertEquals("过敏与不耐受", MemoryCategory.label(MemoryCategory.ALLERGY))
        assertEquals("饮食限制与口味", MemoryCategory.label(MemoryCategory.DIET))
        assertEquals("未知分类", MemoryCategory.label("未知分类"))
        MemoryCategory.all.forEach { assertTrue(MemoryCategory.isValid(it), it) }
        assertTrue(!MemoryCategory.isValid("unknown"))
    }

    // ---------------- nutritionAlerts ----------------

    @Test
    fun noMemory_noAlerts() {
        assertTrue(
            MemoryRules.nutritionAlerts(
                emptyList(), sodiumMg = 900.0, sugarG = 40.0, satFatG = 20.0, energyKJ = 3000.0
            ).isEmpty()
        )
    }

    @Test
    fun sodium_thresholds() {
        val m = listOf(entry(1, "高血压，需要少盐"))

        val bad = MemoryRules.nutritionAlerts(m, 620.0, null, null, null, sodiumNrvPercent = 31)
        assertEquals(1, bad.size)
        assertEquals("bad", bad[0].level)
        assertEquals("钠偏高", bad[0].title)
        assertEquals(1L, bad[0].memoryId)
        assertTrue(bad[0].detail.contains("620"), bad[0].detail)
        assertTrue(bad[0].detail.contains("31%"), bad[0].detail)
        assertTrue(bad[0].detail.contains("高血压"), bad[0].detail)

        val warn = MemoryRules.nutritionAlerts(m, 450.0, null, null, null)
        assertEquals(1, warn.size)
        assertEquals("warn", warn[0].level)
        assertEquals("钠略高", warn[0].title)

        assertTrue(MemoryRules.nutritionAlerts(m, 300.0, null, null, null).isEmpty())
        assertTrue(MemoryRules.nutritionAlerts(m, null, null, null, null).isEmpty())
    }

    @Test
    fun sugar_thresholds() {
        val m = listOf(entry(2, "糖尿病，需要控糖"))

        val bad = MemoryRules.nutritionAlerts(m, null, 16.0, null, null, sugarNrvPercent = 16)
        assertEquals(1, bad.size)
        assertEquals("bad", bad[0].level)
        assertEquals("糖偏高", bad[0].title)
        assertTrue(bad[0].detail.contains("16"), bad[0].detail)

        val warn = MemoryRules.nutritionAlerts(m, null, 11.0, null, null)
        assertEquals("warn", warn[0].level)
        assertEquals("糖略高", warn[0].title)

        assertTrue(MemoryRules.nutritionAlerts(m, null, 8.0, null, null).isEmpty())
    }

    @Test
    fun saturatedFat_andEnergy() {
        val fat = listOf(entry(3, "减脂，控制体重"))
        val sat = MemoryRules.nutritionAlerts(fat, null, null, 6.0, null)
        assertEquals(1, sat.size)
        assertEquals("warn", sat[0].level)
        assertEquals("饱和脂肪偏高", sat[0].title)

        val energy = MemoryRules.nutritionAlerts(fat, null, null, null, 1700.0)
        assertEquals(1, energy.size)
        assertEquals("能量偏高", energy[0].title)
        assertTrue(energy[0].detail.contains("1700"), energy[0].detail)

        // 能量没到阈值
        assertTrue(MemoryRules.nutritionAlerts(fat, null, null, null, 1200.0).isEmpty())

        // 增肌（蛋白类）不是减重目标，高能量不产生提醒
        val muscle = listOf(entry(4, "增肌，要多补充蛋白质"))
        assertTrue(MemoryRules.nutritionAlerts(muscle, null, null, null, 2000.0).isEmpty())
    }

    @Test
    fun keywordBased_ignoresCategory() {
        // 分类写 GOAL，但内容其实是高血压 → 仍按钠提醒
        val m = listOf(entry(5, "高血压", category = MemoryCategory.GOAL))
        assertEquals(1, MemoryRules.nutritionAlerts(m, 700.0, null, null, null).size)
    }

    @Test
    fun oneAlertPerMemory_picksHighestSeverity() {
        // 同一条记忆同时命中钠（bad）和糖（bad），只保留一条，按固定优先级取钠
        val m = listOf(entry(6, "高血压 糖尿病"))
        val alerts = MemoryRules.nutritionAlerts(m, 700.0, 20.0, null, null)
        assertEquals(1, alerts.size)
        assertEquals("bad", alerts[0].level)
        assertEquals("钠偏高", alerts[0].title)
    }

    @Test
    fun noKeyword_noAlert_evenIfHigh() {
        val m = listOf(entry(7, "喜欢尝试各种零食"))
        assertTrue(MemoryRules.nutritionAlerts(m, 900.0, 30.0, 20.0, 3000.0).isEmpty())
    }

    @Test
    fun alerts_sortedByLevelThenMemoryId() {
        val m = listOf(
            entry(10, "少盐"),          // warn
            entry(11, "控糖"),          // bad
            entry(12, "低盐")           // warn
        )
        val alerts = MemoryRules.nutritionAlerts(m, 450.0, 20.0, null, null)
        // id10 钠 warn、id11 糖 bad、id12 钠 warn
        assertEquals(3, alerts.size)
        assertEquals(11L, alerts[0].memoryId) // bad 最前
        assertEquals("bad", alerts[0].level)
        assertEquals(10L, alerts[1].memoryId) // 同 warn 按 id 升序
        assertEquals(12L, alerts[2].memoryId)
    }

    // ---------------- ingredientAlerts ----------------

    @Test
    fun allergy_single() {
        val m = listOf(entry(20, "对花生过敏", category = MemoryCategory.ALLERGY))
        val alerts = MemoryRules.ingredientAlerts(m, "小麦粉、花生、白砂糖")
        assertEquals(1, alerts.size)
        assertEquals("bad", alerts[0].level)
        assertTrue(alerts[0].title.contains("花生"), alerts[0].title)
        assertTrue(alerts[0].detail.contains("花生"), alerts[0].detail)
    }

    @Test
    fun allergy_multipleMergedIntoOne() {
        val m = listOf(entry(21, "对花生和牛奶过敏", category = MemoryCategory.ALLERGY))
        val alerts = MemoryRules.ingredientAlerts(m, "花生、全脂奶粉")
        assertEquals(1, alerts.size, "多个过敏原应合并为一条")
        assertEquals("bad", alerts[0].level)
        assertTrue(alerts[0].title.contains("花生"), alerts[0].title)
        assertTrue(alerts[0].title.contains("牛奶"), alerts[0].title)
    }

    @Test
    fun allergy_keywordFromContentNotCategory() {
        // 分类是 HEALTH，但内容写了过敏 → 仍按过敏原匹配
        val m = listOf(entry(22, "孩子对芒果过敏", category = MemoryCategory.HEALTH))
        assertEquals(1, MemoryRules.ingredientAlerts(m, "芒果果肉").size)
    }

    @Test
    fun nutritionOnlyMemory_doesNotTouchIngredients() {
        val m = listOf(entry(23, "高血压，需要少盐"))
        assertTrue(MemoryRules.ingredientAlerts(m, "花生、猪肉、全脂奶粉").isEmpty())
    }

    @Test
    fun vegetarian_flagsAnimalIngredients() {
        val m = listOf(entry(24, "素食", category = MemoryCategory.DIET))
        val alerts = MemoryRules.ingredientAlerts(m, "猪肉、鸡肉、食用盐")
        assertEquals(1, alerts.size)
        assertEquals("warn", alerts[0].level)
        assertEquals("含动物性成分", alerts[0].title)
    }

    @Test
    fun vegetarian_avoidsFalsePositives() {
        val m = listOf(entry(25, "纯素", category = MemoryCategory.DIET))
        assertTrue(MemoryRules.ingredientAlerts(m, "肉桂、芒果果肉、食用盐").isEmpty())
    }

    @Test
    fun lactoseIntolerance() {
        val m = listOf(entry(26, "乳糖不耐", category = MemoryCategory.HEALTH))
        val alerts = MemoryRules.ingredientAlerts(m, "全脂乳粉、白砂糖")
        assertEquals(1, alerts.size)
        assertEquals("warn", alerts[0].level)
        assertEquals("含乳制品", alerts[0].title)
    }

    @Test
    fun milkAllergy_isAllergyNotLactose() {
        val m = listOf(entry(27, "对牛奶过敏", category = MemoryCategory.ALLERGY))
        val alerts = MemoryRules.ingredientAlerts(m, "全脂乳粉")
        assertEquals(1, alerts.size)
        assertEquals("bad", alerts[0].level)
        assertTrue(alerts[0].title.contains("牛奶"), alerts[0].title)
    }

    @Test
    fun gout_highPurine() {
        val m = listOf(entry(28, "痛风，尿酸高", category = MemoryCategory.HEALTH))
        val alerts = MemoryRules.ingredientAlerts(m, "猪肝、啤酒")
        assertEquals(1, alerts.size)
        assertEquals("info", alerts[0].level)
        assertEquals("可能含高嘌呤食材", alerts[0].title)
    }

    @Test
    fun ingredient_oneAlertPerMemory() {
        // 同一条记忆既能判过敏又能判素食 → 只保留严重度更高的过敏
        val m = listOf(entry(29, "素食，对花生过敏", category = MemoryCategory.DIET))
        val alerts = MemoryRules.ingredientAlerts(m, "花生、猪肉")
        assertEquals(1, alerts.size)
        assertEquals("bad", alerts[0].level)
        assertTrue(alerts[0].title.contains("过敏原"), alerts[0].title)
    }

    @Test
    fun ingredient_sortedByLevelThenMemoryId() {
        val m = listOf(
            entry(30, "痛风", category = MemoryCategory.HEALTH),      // info
            entry(31, "对花生过敏", category = MemoryCategory.ALLERGY), // bad
            entry(32, "素食", category = MemoryCategory.DIET)          // warn
        )
        val alerts = MemoryRules.ingredientAlerts(m, "猪肝、花生、猪肉")
        assertEquals(3, alerts.size)
        assertEquals(31L, alerts[0].memoryId)
        assertEquals("bad", alerts[0].level)
        assertEquals(32L, alerts[1].memoryId)
        assertEquals("warn", alerts[1].level)
        assertEquals(30L, alerts[2].memoryId)
        assertEquals("info", alerts[2].level)
    }

    @Test
    fun ingredient_emptyText_noAlerts() {
        val m = listOf(entry(33, "对花生过敏"))
        assertTrue(MemoryRules.ingredientAlerts(m, "   ").isEmpty())
    }

    // ---------------- MemoryDigest ----------------

    @Test
    fun digest_empty() {
        assertEquals("", MemoryDigest.build(emptyList()))
    }

    @Test
    fun digest_format_andOrder() {
        val day = 86_400_000L
        val entries = listOf(
            entry(40, "高血压，需要少盐", MemoryCategory.HEALTH, now - 3 * day, mentions = 2),
            entry(41, "减脂", MemoryCategory.GOAL, now - day, mentions = 1)
        )
        val text = MemoryDigest.build(entries)
        assertTrue(text.startsWith("用户记忆（共 2 条）："), text)
        assertTrue(text.contains("[健康状况] 高血压，需要少盐（3天前提到，共2次）"), text)
        assertTrue(text.contains("[饮食目标] 减脂（昨天提到）"), text)
        // 分类顺序：健康状况在饮食目标之前
        assertTrue(text.indexOf("[健康状况]") < text.indexOf("[饮食目标]"), text)
        // mentions==1 不显示“共1次”
        assertTrue(!text.contains("共1次"), text)
    }

    @Test
    fun digest_truncationKeepsEachCategory() {
        val day = 86_400_000L
        val entries = ArrayList<MemoryEntry>()
        var id = 100L
        for (i in 0 until 30) {
            entries += entry(id++, "高血压", MemoryCategory.HEALTH, now - (i + 1) * day)
        }
        for (i in 0 until 30) {
            entries += entry(id++, "减脂", MemoryCategory.GOAL, now - (i + 1) * day)
        }
        val maxChars = 160
        val text = MemoryDigest.build(entries, maxChars)
        assertTrue(text.length <= maxChars, "length=${text.length}")
        assertTrue(text.contains("[健康状况]"), text)
        assertTrue(text.contains("[饮食目标]"), text)
        assertTrue(text.contains("…"), text)
    }

    @Test
    fun digest_smallMaxChars_staysWithinBudget() {
        val day = 86_400_000L
        val entries = (0 until 20).map {
            entry(200L + it, "高血压，需要长期少盐低脂饮食", MemoryCategory.HEALTH, now - (it + 1) * day, mentions = 3)
        }
        for (maxChars in listOf(10, 30, 60, 120)) {
            val text = MemoryDigest.build(entries, maxChars)
            assertTrue(text.length <= maxChars, "max=$maxChars length=${text.length} text=$text")
        }
    }

    @Test
    fun digest_unknownCategoryUsesKey() {
        val text = MemoryDigest.build(listOf(entry(300, "自定义内容", "custom")))
        assertTrue(text.contains("[custom] 自定义内容"), text)
    }

    @Test
    fun allergy_needsExplicitAllergyEvidence() {
        // 只是「常喝牛奶」不是过敏史，不能弹出 bad 级「你记录过对牛奶过敏」
        val m = listOf(entry(31, "早餐习惯喝牛奶、吃一个鸡蛋", category = MemoryCategory.PROFILE))
        assertTrue(MemoryRules.ingredientAlerts(m, "生牛乳、全脂乳粉、鸡蛋").none { it.level == "bad" })
    }

    @Test
    fun allergy_familyMemoryDoesNotApplyToUser() {
        val m = listOf(entry(32, "孩子对牛奶过敏", category = MemoryCategory.FAMILY))
        assertTrue(MemoryRules.ingredientAlerts(m, "全脂乳粉").isEmpty())
    }
}
