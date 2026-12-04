package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DietQualityTest {

    private fun meal(type: String, vararg foods: Pair<String, String>, at: Long = BASE) =
        DietMeal(type, at, foods.map { DietFood(it.first, it.second) })

    private fun report(meals: List<DietMeal>, waterMl: Int = 0) = DietQuality.analyzeDay(meals, waterMl)

    /** 周报口径：过去的日子按记录完整度判断。 */
    private fun pastDay(meals: List<DietMeal>) = DietQuality.analyzeDay(meals, flagIncompleteRecord = true)

    private fun dim(r: DietDayReport, id: String) = r.dimensions.first { it.id == id }

    // ---- FoodTagger ----

    @Test
    fun `tagger recognises dark vegetable, grain, dairy, processed meat`() {
        assertTrue(FoodTag.DARK_VEG in FoodTagger.tags("清炒菠菜", "蔬菜"))
        assertTrue(FoodTag.VEG in FoodTagger.tags("清炒菠菜", "蔬菜"))
        assertTrue(FoodTag.WHOLE_GRAIN in FoodTagger.tags("糙米饭", "主食"))
        assertTrue(FoodTag.DAIRY in FoodTagger.tags("无糖酸奶", "奶类"))
        assertTrue(FoodTag.PROCESSED_MEAT in FoodTagger.tags("香肠", "蛋白质"))
    }

    @Test
    fun `tagger falls back to category when name has no keyword`() {
        assertTrue(FoodTag.VEG in FoodTagger.tags("神秘小炒", "蔬菜"))
        assertTrue(FoodTag.FRUIT in FoodTagger.tags("神秘食物", "水果"))
        assertTrue(FoodTag.DAIRY in FoodTagger.tags("神秘饮品", "奶类"))
        assertTrue(FoodTag.REFINED_GRAIN in FoodTagger.tags("神秘主食", "主食"))
    }

    @Test
    fun `tagger flags fried sugary drink and dessert`() {
        assertTrue(FoodTag.FRIED in FoodTagger.tags("炸鸡", "蛋白质"))
        assertTrue(FoodTag.SUGARY_DRINK in FoodTagger.tags("珍珠奶茶", "零食甜点"))
        assertTrue(FoodTag.DESSERT in FoodTagger.tags("奶油蛋糕", "零食甜点"))
    }

    // ---- analyzeDay 结构与状态 ----

    @Test
    fun `empty day gives a single info diversity dimension`() {
        val r = report(emptyList())
        assertEquals(0, r.foodKinds)
        assertEquals(1, r.dimensions.size)
        assertEquals(DietStatus.INFO, r.dimensions[0].status)
    }

    @Test
    fun `diversity status follows kind count thresholds`() {
        val few = report(listOf(meal("午餐", "米饭" to "主食")))
        assertEquals(DietStatus.WARN, dim(few, DietQuality.ID_DIVERSITY).status)

        val mid = report(
            listOf(
                meal(
                    "午餐",
                    "米饭" to "主食", "炒青菜" to "蔬菜", "鸡胸肉" to "蛋白质",
                    "苹果" to "水果", "酸奶" to "奶类", "豆腐" to "蛋白质"
                )
            )
        )
        assertEquals(6, mid.foodKinds)
        assertEquals(DietStatus.INFO, dim(mid, DietQuality.ID_DIVERSITY).status)

        val many = (1..12).map { "食物$it" to "其他" }
        val rich = report(listOf(meal("午餐", *many.toTypedArray())))
        assertEquals(DietStatus.GOOD, dim(rich, DietQuality.ID_DIVERSITY).status)
    }

    @Test
    fun `veg fruit warns when neither present and good when both plus dark`() {
        val none = report(listOf(meal("午餐", "米饭" to "主食")))
        assertEquals(DietStatus.WARN, dim(none, DietQuality.ID_VEG_FRUIT).status)

        val onlyVeg = report(listOf(meal("午餐", "炒青菜" to "蔬菜")))
        assertEquals(DietStatus.INFO, dim(onlyVeg, DietQuality.ID_VEG_FRUIT).status)

        val both = report(listOf(meal("午餐", "炒菠菜" to "蔬菜", "苹果" to "水果")))
        assertEquals(DietStatus.GOOD, dim(both, DietQuality.ID_VEG_FRUIT).status)
        assertTrue(dim(both, DietQuality.ID_VEG_FRUIT).detail.contains("深色"))
    }

    @Test
    fun `dairy soy nuts counts present groups`() {
        val zero = report(listOf(meal("午餐", "米饭" to "主食")))
        assertEquals(DietStatus.WARN, dim(zero, DietQuality.ID_DAIRY_SOY_NUTS).status)

        val one = report(listOf(meal("午餐", "牛奶" to "奶类")))
        assertEquals(DietStatus.INFO, dim(one, DietQuality.ID_DAIRY_SOY_NUTS).status)

        val two = report(listOf(meal("加餐", "牛奶" to "奶类", "核桃" to "零食甜点")))
        assertEquals(DietStatus.GOOD, dim(two, DietQuality.ID_DAIRY_SOY_NUTS).status)
    }

    @Test
    fun `whole grain good, refined only info`() {
        val refined = report(listOf(meal("午餐", "白米饭" to "主食")))
        assertEquals(DietStatus.INFO, dim(refined, DietQuality.ID_WHOLE_GRAIN).status)

        val whole = report(listOf(meal("午餐", "糙米饭" to "主食")))
        assertEquals(DietStatus.GOOD, dim(whole, DietQuality.ID_WHOLE_GRAIN).status)
    }

    @Test
    fun `processed meat warns and multiple sources are good`() {
        val processed = report(listOf(meal("午餐", "香肠" to "蛋白质", "鸡蛋" to "蛋白质")))
        assertEquals(DietStatus.WARN, dim(processed, DietQuality.ID_PROTEIN).status)

        val multi = report(listOf(meal("午餐", "鸡蛋" to "蛋白质", "清蒸鱼" to "蛋白质")))
        assertEquals(DietStatus.GOOD, dim(multi, DietQuality.ID_PROTEIN).status)
    }

    @Test
    fun `oil salt escalates with fried and pickled`() {
        val clean = report(listOf(meal("午餐", "白灼虾" to "蛋白质")))
        assertEquals(DietStatus.GOOD, dim(clean, DietQuality.ID_OIL_SALT).status)

        // 单次炸或腌只 INFO；≥2 次才 WARN。不因「煎蛋」「咸菜」这类宽词误伤。
        val onePickled = report(listOf(meal("午餐", "榨菜" to "蔬菜")))
        assertEquals(DietStatus.INFO, dim(onePickled, DietQuality.ID_OIL_SALT).status)

        val oneFried = report(listOf(meal("午餐", "炸鸡" to "蛋白质")))
        assertEquals(DietStatus.INFO, dim(oneFried, DietQuality.ID_OIL_SALT).status)

        val both = report(listOf(meal("午餐", "炸鸡" to "蛋白质", "榨菜" to "蔬菜")))
        assertEquals(DietStatus.WARN, dim(both, DietQuality.ID_OIL_SALT).status)

        assertEquals(DietStatus.GOOD, dim(report(listOf(meal("早餐", "煎蛋" to "蛋白质"))), DietQuality.ID_OIL_SALT).status)
    }

    @Test
    fun `sugar warns only when present`() {
        assertEquals(DietStatus.GOOD, dim(report(listOf(meal("午餐", "米饭" to "主食"))), DietQuality.ID_SUGAR).status)
        assertEquals(DietStatus.WARN, dim(report(listOf(meal("加餐", "奶茶" to "零食甜点"))), DietQuality.ID_SUGAR).status)
    }

    @Test
    fun `regularity depends on main meals covered`() {
        val one = report(listOf(meal("午餐", "米饭" to "主食")))
        assertEquals(DietStatus.WARN, dim(one, DietQuality.ID_REGULARITY).status)

        val three = report(
            listOf(
                meal("早餐", "牛奶" to "奶类", at = BASE),
                meal("午餐", "米饭" to "主食", at = BASE + 4 * HOUR),
                meal("晚餐", "青菜" to "蔬菜", at = BASE + 9 * HOUR)
            )
        )
        assertEquals(DietStatus.GOOD, dim(three, DietQuality.ID_REGULARITY).status)
        assertTrue(dim(three, DietQuality.ID_REGULARITY).detail.contains("9 小时"))
    }

    @Test
    fun `partial day regularity ignores meals that are not due yet`() {
        // 中午只有早餐记录：晚餐、午餐都还没到时间，不能算漏餐。
        val noon = clockAt(12, 30)
        val one = DietQuality.analyzeDay(
            listOf(meal("早餐", "牛奶" to "奶饮")), now = noon
        )
        val noonDim = dim(one, DietQuality.ID_REGULARITY)
        assertEquals(DietStatus.GOOD, noonDim.status)
        assertTrue(noonDim.detail.contains("午餐、晚餐还没到时候，不算漏餐"))
        assertFalse(noonDim.detail.contains("晚餐已过用餐时间"))

        // 下午已过午餐时间但没记录午餐：提醒漏的这一餐，而不是三餐都不齐。
        val afternoon = DietQuality.analyzeDay(
            listOf(meal("早餐", "牛奶" to "奶饮")), now = clockAt(15, 10)
        )
        val afternoonDim = dim(afternoon, DietQuality.ID_REGULARITY)
        assertEquals(DietStatus.INFO, afternoonDim.status)
        assertTrue(afternoonDim.detail.contains("午餐已过用餐时间还没记录"))
    }

    @Test
    fun `partial day regularity does not call a recorded meal not due yet`() {
        // 12:30 午餐还没过用餐时间，但已经记了：只剩晚餐算「还没到时候」。
        val r = DietQuality.analyzeDay(listOf(meal("午餐", "米饭" to "主食")), now = clockAt(12, 30))
        val detail = dim(r, DietQuality.ID_REGULARITY).detail
        assertTrue(detail.contains("今天已记录午餐"), detail)
        assertTrue(detail.contains("，晚餐还没到时候，不算漏餐"), detail)
        assertFalse(detail.contains("午餐、晚餐还没到时候"), detail)
    }

    @Test
    fun `partial day regularity becomes good when due meals are covered`() {
        val r = DietQuality.analyzeDay(
            listOf(meal("早餐", "牛奶" to "奶饮"), meal("午餐", "米饭" to "主食")),
            now = clockAt(15, 10)
        )
        assertEquals(DietStatus.GOOD, dim(r, DietQuality.ID_REGULARITY).status)
    }

    @Test
    fun `after dinner time partial day matches full day rule`() {
        val late = DietQuality.analyzeDay(
            listOf(meal("午餐", "米饭" to "主食")), now = clockAt(21, 30)
        )
        assertEquals(DietStatus.WARN, dim(late, DietQuality.ID_REGULARITY).status)
        assertFalse(dim(late, DietQuality.ID_REGULARITY).detail.contains("还没到时候"))
    }

    @Test
    fun `water thresholds`() {
        assertEquals(DietStatus.INFO, dim(report(listOf(meal("午餐", "米饭" to "主食")), 0), DietQuality.ID_WATER).status)
        assertEquals(DietStatus.WARN, dim(report(listOf(meal("午餐", "米饭" to "主食")), 500), DietQuality.ID_WATER).status)
        assertEquals(DietStatus.GOOD, dim(report(listOf(meal("午餐", "米饭" to "主食")), 1600), DietQuality.ID_WATER).status)
    }

    @Test
    fun `report has ten dimensions and summary reflects warnings`() {
        val r = report(listOf(meal("午餐", "炸鸡" to "蛋白质", "奶茶" to "零食甜点")))
        assertEquals(10, r.dimensions.size)
        assertTrue(r.hasWarn)
        assertTrue(r.summary.contains("种食物"))
        assertFalse(r.summary.isBlank())
    }

    // ---- 特定人群 ----

    private fun mem(category: String, content: String) =
        MemoryEntry(1, category, content, BASE, BASE, 1)

    @Test
    fun `detect pregnancy lactation elderly child teen vegetarian from memories`() {
        assertEquals(setOf(SpecialGroup.PREGNANCY), DietGroupRules.detect(listOf(mem(MemoryCategory.STAGE, "怀孕 20 周"))))
        assertEquals(setOf(SpecialGroup.LACTATION), DietGroupRules.detect(listOf(mem(MemoryCategory.STAGE, "哺乳期"))))
        assertEquals(setOf(SpecialGroup.ELDERLY), DietGroupRules.detect(listOf(mem(MemoryCategory.PROFILE, "68 岁"))))
        assertEquals(setOf(SpecialGroup.CHILD), DietGroupRules.detect(listOf(mem(MemoryCategory.PROFILE, "6 岁"))))
        assertEquals(setOf(SpecialGroup.TEEN), DietGroupRules.detect(listOf(mem(MemoryCategory.PROFILE, "15岁"))))
        assertEquals(setOf(SpecialGroup.VEGETARIAN), DietGroupRules.detect(listOf(mem(MemoryCategory.DIET, "吃素"))))
    }

    @Test
    fun `age bands are child 1-11 teen 12-17 adult 18-64 elderly 65+`() {
        fun groupsFor(age: Int) = DietGroupRules.detect(listOf(mem(MemoryCategory.PROFILE, "$age 岁")))

        assertEquals(setOf(SpecialGroup.CHILD), groupsFor(11))
        assertEquals(setOf(SpecialGroup.TEEN), groupsFor(12))
        assertEquals(setOf(SpecialGroup.TEEN), groupsFor(17))
        assertTrue(groupsFor(18).isEmpty(), "18 岁是成人，不该命中青少年规则")
        assertTrue(groupsFor(35).isEmpty())
        assertTrue(groupsFor(64).isEmpty())
        assertEquals(setOf(SpecialGroup.ELDERLY), groupsFor(65))
    }

    @Test
    fun `detect ignores family category and unrelated profile`() {
        assertTrue(DietGroupRules.detect(listOf(mem(MemoryCategory.FAMILY, "女儿 5 岁"))).isEmpty())
        assertTrue(DietGroupRules.detect(listOf(mem(MemoryCategory.PROFILE, "身高 175cm"))).isEmpty())
    }

    @Test
    fun `pregnancy adds special dimensions when passed`() {
        val r = DietQuality.analyzeDay(
            listOf(meal("午餐", "牛奶" to "奶类", "炒菠菜" to "蔬菜")),
            groups = setOf(SpecialGroup.PREGNANCY)
        )
        assertEquals(2, r.special.size)
        assertTrue(r.special.any { it.id == "g_pregnancy_nutrition" })
        assertEquals(DietStatus.GOOD, r.special.first { it.id == "g_pregnancy_nutrition" }.status)
    }

    @Test
    fun `elderly warns when protein sources are missing`() {
        val r = DietQuality.analyzeDay(
            listOf(meal("午餐", "白粥" to "主食")),
            groups = setOf(SpecialGroup.ELDERLY)
        )
        assertEquals(DietStatus.WARN, r.special.first { it.id == "g_elderly" }.status)
    }

    @Test
    fun `no groups means no special dimensions`() {
        val r = report(listOf(meal("午餐", "米饭" to "主食")))
        assertTrue(r.special.isEmpty())
    }

    @Test
    fun tagHintsCanSupplyProcessingAndDarkVeg() {
        val m = DietMeal(
            "午餐", BASE, listOf(
                DietFood("自制鸡腿", "蛋白质", setOf(FoodTag.FRIED)),
                DietFood("米饭", "主食"),
                DietFood("时蔬", "蔬菜", setOf(FoodTag.DARK_VEG))
            )
        )
        val r = DietQuality.analyzeDay(listOf(m))
        // tagHints 提供 FRIED；单次炸只 INFO（≥2 才 WARN）
        assertEquals(DietStatus.INFO, dim(r, DietQuality.ID_OIL_SALT).status)
        assertTrue(dim(r, DietQuality.ID_VEG_FRUIT).status != DietStatus.WARN)

        val withPickled = DietMeal(
            "午餐", BASE, listOf(
                DietFood("自制鸡腿", "蛋白质", setOf(FoodTag.FRIED)),
                DietFood("榨菜", "蔬菜", setOf(FoodTag.PICKLED_SALTED))
            )
        )
        assertEquals(DietStatus.WARN, dim(DietQuality.analyzeDay(listOf(withPickled)), DietQuality.ID_OIL_SALT).status)
    }

    // ---- 升糖倾向 ----

    @Test
    fun `glycemic dimension warns when two high GI staples in one day`() {
        val r = report(listOf(meal("午餐", "大米饭" to "主食", "馒头" to "主食")))
        val g = dim(r, DietQuality.ID_GLYCEMIC)
        assertEquals(DietStatus.WARN, g.status)
        assertTrue(g.detail.contains("GI"))
        // 位置紧跟添加糖之后、规律进餐之前，界面按此顺序展示
        assertEquals(7, r.dimensions.indexOfFirst { it.id == DietQuality.ID_GLYCEMIC })
    }

    @Test
    fun `glycemic dimension is good when matched foods are all low GI`() {
        val g = dim(report(listOf(meal("早餐", "苹果" to "水果", "牛奶" to "奶类"))), DietQuality.ID_GLYCEMIC)
        assertEquals(DietStatus.GOOD, g.status)
        assertTrue(g.detail.contains("低 GI"))
    }

    @Test
    fun `same meal protein buffers high GI staple into info`() {
        val g = dim(report(listOf(meal("午餐", "米饭" to "主食", "牛奶" to "奶类"))), DietQuality.ID_GLYCEMIC)
        assertEquals(DietStatus.INFO, g.status)
        assertTrue(g.detail.contains("同餐"))
    }

    @Test
    fun `braised cooking alone counts toward oil salt`() {
        val m = DietMeal("午餐", BASE, listOf(DietFood("红烧肉", "蛋白质", cooking = CookingMethod.BRAISED.key)))
        assertEquals(DietStatus.INFO, dim(DietQuality.analyzeDay(listOf(m)), DietQuality.ID_OIL_SALT).status)
    }

    @Test
    fun tipsSuggestFixesForWarnedDimensions() {
        val m = DietMeal(
            "午餐", BASE, listOf(
                DietFood("炸鸡", "蛋白质", setOf(FoodTag.FRIED)),
                DietFood("可乐", "零食甜点", setOf(FoodTag.SUGARY_DRINK))
            )
        )
        val r = DietQuality.analyzeDay(listOf(m))
        assertTrue(r.hasWarn)
        assertTrue(r.tips.isNotEmpty())
        assertEquals(3, r.tips.size.coerceAtMost(3))
    }

    // ---- 过去日期与记录完整度 ----

    @Test
    fun `past day wording says this day instead of today`() {
        val past = DietQuality.analyzeDay(
            listOf(
                meal("早餐", "牛奶" to "奶类", at = BASE),
                meal("午餐", "米饭" to "主食", "青菜" to "蔬菜", at = BASE + 4 * HOUR)
            )
        )
        val texts = past.dimensions.map { it.detail } + past.summary
        assertTrue(texts.none { it.contains("今天") }, "过去的日子不该写「今天」：$texts")
        assertTrue(dim(past, DietQuality.ID_DIVERSITY).detail.startsWith("这天"))
        assertEquals("这天没有饮水记录。", dim(past, DietQuality.ID_WATER).detail)
        assertTrue(past.summary.startsWith("这天吃了"))
    }

    @Test
    fun `today keeps today wording`() {
        val today = DietQuality.analyzeDay(listOf(meal("早餐", "牛奶" to "奶类")), now = clockAt(12))
        assertTrue(dim(today, DietQuality.ID_DIVERSITY).detail.startsWith("今天"))
        assertEquals("今天还没有饮水记录。", dim(today, DietQuality.ID_WATER).detail)
    }

    @Test
    fun `past day with fewer than two main meals is incomplete and has no warn`() {
        val r = pastDay(listOf(meal("早餐", "米饭" to "主食")))
        assertFalse(r.hasWarn, "记录不全的过去日不该判「需补」：${r.dimensions.filter { it.status == DietStatus.WARN }}")
        assertTrue(r.summary.contains("记录不全"))
        assertTrue(r.tips.isEmpty())
    }

    @Test
    fun `complete past day still warns and today with one meal is not incomplete`() {
        val past = pastDay(
            listOf(
                meal("早餐", "奶茶" to "零食甜点", at = BASE),
                meal("午餐", "米饭" to "主食", at = BASE + 4 * HOUR)
            )
        )
        assertFalse(past.recordIncomplete)
        assertEquals(2, past.mainMealCount)
        assertEquals(DietStatus.WARN, dim(past, DietQuality.ID_SUGAR).status)

        val today = DietQuality.analyzeDay(listOf(meal("早餐", "奶茶" to "零食甜点")), now = clockAt(9), flagIncompleteRecord = true)
        assertFalse(today.recordIncomplete, "今天还没过完时沿用原有逻辑")
        assertEquals(DietStatus.WARN, dim(today, DietQuality.ID_SUGAR).status)
    }

    @Test
    fun `sparse water log on a past day is not judged as a shortfall`() {
        val meals = listOf(
            meal("早餐", "鸡蛋" to "蛋白质", at = BASE),
            meal("午餐", "米饭" to "主食", at = BASE + 4 * HOUR)
        )
        val past = DietQuality.analyzeDay(meals, waterMl = 250, flagIncompleteRecord = true)
        assertFalse(past.recordIncomplete)
        assertEquals(DietStatus.INFO, dim(past, DietQuality.ID_WATER).status)
        assertEquals("这天只记了约 250 ml 饮水，可能没记全。", dim(past, DietQuality.ID_WATER).detail)

        // 记够了照常算良好；一杯没记和记了一杯同样是「留意」，多记不会让评价变差。
        assertEquals(DietStatus.GOOD, dim(DietQuality.analyzeDay(meals, waterMl = 1600, flagIncompleteRecord = true), DietQuality.ID_WATER).status)
        assertEquals(DietStatus.INFO, dim(DietQuality.analyzeDay(meals, waterMl = 0, flagIncompleteRecord = true), DietQuality.ID_WATER).status)

        // 今天、以及没打开开关的调用方，仍按饮水量阈值判「需补」。
        val today = DietQuality.analyzeDay(meals, waterMl = 250, now = clockAt(20), flagIncompleteRecord = true)
        assertEquals(DietStatus.WARN, dim(today, DietQuality.ID_WATER).status)
        assertEquals("今天饮水约 250 ml。", dim(today, DietQuality.ID_WATER).detail)
        assertEquals(DietStatus.WARN, dim(DietQuality.analyzeDay(meals, waterMl = 250), DietQuality.ID_WATER).status)
    }

    @Test
    fun `without the flag a past day is judged as a whole day`() {
        // 饮食页、咨询工具等调用方不传开关：只记一顿的日子也照整天逐项评估。
        val r = report(listOf(meal("午餐", "炸鸡" to "蛋白质", "榨菜" to "蔬菜")))
        assertFalse(r.recordIncomplete)
        assertEquals(DietStatus.WARN, dim(r, DietQuality.ID_OIL_SALT).status)
    }

    @Test
    fun `incomplete past day with only snacks says so`() {
        val r = pastDay(listOf(meal("加餐", "苹果" to "水果")))
        assertTrue(r.recordIncomplete)
        assertEquals(0, r.mainMealCount)
        assertEquals("这天只记了加餐，记录不全，不逐项评估。", r.summary)
    }

    @Test
    fun `past empty day does not say today`() {
        val r = DietQuality.analyzeDay(emptyList())
        assertEquals("这天没有记录。", r.summary)
        assertEquals("今天还没有记录，先记一餐看看结构吧。", DietQuality.analyzeDay(emptyList(), now = clockAt(9)).summary)
    }

    @Test
    fun `veg fruit wording reads naturally`() {
        fun detail(vararg foods: Pair<String, String>) =
            dim(report(listOf(meal("午餐", *foods))), DietQuality.ID_VEG_FRUIT).detail
        assertEquals("有蔬菜且含深色蔬菜，但没记录到水果。", detail("炒菠菜" to "蔬菜"))
        assertEquals("有蔬菜且含深色蔬菜，也有水果。", detail("炒菠菜" to "蔬菜", "苹果" to "水果"))
        assertEquals("有蔬菜和水果，但没看到深色蔬菜。", detail("炒冬瓜" to "蔬菜", "苹果" to "水果"))
        assertEquals("有蔬菜，但没看到深色蔬菜，也没记录到水果。", detail("炒冬瓜" to "蔬菜"))
        assertEquals("有水果，但没记录到蔬菜。", detail("苹果" to "水果"))
        assertEquals("没记录到蔬菜和水果。", detail("米饭" to "主食"))
    }

    companion object {
        private const val BASE = 1_700_000_000_000L
        private const val HOUR = 3_600_000L

        /** 今天某一时刻（默认时区），用于「今天还没过完」的用例。 */
        private fun clockAt(hour: Int, minute: Int = 0): Long =
            java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, hour)
                set(java.util.Calendar.MINUTE, minute)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
    }
}
