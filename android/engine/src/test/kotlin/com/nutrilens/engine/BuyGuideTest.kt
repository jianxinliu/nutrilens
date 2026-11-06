package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BuyGuideTest {

    @Test
    fun `catalog covers daily packaged categories with four dimensions`() {
        assertTrue(BuyGuideLibrary.all.size >= 35, "expected refreshed daily catalog")
        BuyGuideLibrary.all.forEach { g ->
            assertTrue(g.title.isNotBlank(), g.id)
            assertTrue(g.keywords.isNotEmpty(), g.id)
            assertTrue(g.purpose.isNotBlank(), g.id)
            assertTrue(g.health.isNotBlank(), g.id)
            assertTrue(g.effect.isNotBlank(), g.id)
            assertTrue(g.economy.isNotBlank(), g.id)
            assertTrue(
                g.effect.contains("宣称") || g.effect.contains("宣传") || g.effect.contains("标"),
                "effect should talk about claim vs evidence: ${g.id}"
            )
        }
    }

    @Test
    fun `matches starter and expanded categories by longer keyword`() {
        assertEquals("chocolate", BuyGuideLibrary.match("歌帝梵黑巧克力")?.id)
        assertEquals("rice", BuyGuideLibrary.match("五常稻花香大米")?.id)
        assertEquals("liquid_milk", BuyGuideLibrary.match("全脂纯牛奶")?.id)
        assertEquals("yogurt", BuyGuideLibrary.match("希腊酸奶")?.id)
        assertEquals("soy_sauce", BuyGuideLibrary.match("特级生抽酱油")?.id)
        assertEquals("cooking_oil", BuyGuideLibrary.match("物理压榨花生油")?.id)
        assertEquals("biscuit", BuyGuideLibrary.match("夹心饼干")?.id)
        assertEquals("beverage", BuyGuideLibrary.match("果味汽水饮料")?.id)

        assertEquals("pickled_veg", BuyGuideLibrary.match("东方甄选坛腌酸菜")?.id)
        assertEquals("cheese", BuyGuideLibrary.match("儿童奶酪棒")?.id)
        assertEquals("milk_drink", BuyGuideLibrary.match("草莓味含乳饮料")?.id)
        assertEquals("vinegar", BuyGuideLibrary.match("山西老陈醋")?.id)
        assertEquals("salt", BuyGuideLibrary.match("加碘食用盐")?.id)
        assertEquals("nuts", BuyGuideLibrary.match("每日坚果混合装")?.id)
        assertEquals("chips", BuyGuideLibrary.match("原味薯片")?.id)
        assertEquals("instant_noodles", BuyGuideLibrary.match("红烧牛肉方便面")?.id)
        assertEquals("sausage", BuyGuideLibrary.match("火腿肠")?.id)
        assertEquals("frozen_food", BuyGuideLibrary.match("速冻水饺")?.id)
        assertEquals("oatmeal", BuyGuideLibrary.match("即食燕麦片")?.id)
        assertEquals("coffee", BuyGuideLibrary.match("冷萃咖啡液")?.id)
        assertEquals("canned_food", BuyGuideLibrary.match("番茄罐头")?.id)
        assertEquals("honey_jam", BuyGuideLibrary.match("纯蜂蜜")?.id)
        assertEquals("egg", BuyGuideLibrary.match("新鲜鸡蛋")?.id)
        assertEquals("soy_products", BuyGuideLibrary.match("香干豆腐干")?.id)
        assertEquals("self_heating", BuyGuideLibrary.match("自热火锅")?.id)
        assertEquals("flour_noodles", BuyGuideLibrary.match("高筋小麦粉")?.id)
        assertEquals("sauce_condiment", BuyGuideLibrary.match("郫县豆瓣酱")?.id)
        assertEquals("cooking_wine", BuyGuideLibrary.match("葱姜料酒")?.id)
        assertEquals("candy", BuyGuideLibrary.match("果汁软糖")?.id)

        assertEquals("bread", BuyGuideLibrary.match("全麦切片面包")?.id)
        assertEquals("dried_fruit", BuyGuideLibrary.match("无添加糖芒果干")?.id)
        assertEquals("jerky", BuyGuideLibrary.match("靖江猪肉脯")?.id)
        assertEquals("porridge_can", BuyGuideLibrary.match("桂圆莲子八宝粥")?.id)
        assertEquals("dried_goods", BuyGuideLibrary.match("东北黑木耳")?.id)
        assertEquals("instant_mix", BuyGuideLibrary.match("黑芝麻糊")?.id)
        assertEquals("tea", BuyGuideLibrary.match("明前龙井茶叶")?.id)
    }

    @Test
    fun `standard code can resolve category when name is vague`() {
        assertEquals("liquid_milk", BuyGuideLibrary.match("乳制品", "GB 25190-2010")?.id)
        assertEquals("rice", BuyGuideLibrary.match("粮食", "GB/T 1354")?.id)
        assertEquals("soy_sauce", BuyGuideLibrary.match("调味品", "GB/T 18186-2000")?.id)
        assertEquals("pickled_veg", BuyGuideLibrary.match("调味小菜", "GB 2714")?.id)
        assertEquals("yogurt", BuyGuideLibrary.match("乳制品", "GB 19302")?.id)
        assertEquals("frozen_food", BuyGuideLibrary.match("冷冻食品", "GB 19295")?.id)
    }

    @Test
    fun `unknown product returns null`() {
        assertNull(BuyGuideLibrary.match(""))
        assertNull(BuyGuideLibrary.match("未知小众特产XYZ"))
        assertNotNull(BuyGuideLibrary.match("黑巧克力"))
    }

    @Test
    fun `longer food keyword beats shorter overlapping token`() {
        // 花生油 should not fall into 坚果炒货 just because of 花生
        assertEquals("cooking_oil", BuyGuideLibrary.match("古法花生油")?.id)
        // 乳酸菌饮料 is beverage-like milk drink naming; prefer longer beverage/milk_drink phrases
        assertEquals("beverage", BuyGuideLibrary.match("原味乳酸菌饮料")?.id)
        // 茶饮料 / 方便粉丝 should not fall into 茶叶 / 干货粉丝
        assertEquals("beverage", BuyGuideLibrary.match("康师傅冰红茶")?.id)
        assertEquals("instant_noodles", BuyGuideLibrary.match("酸辣方便粉丝")?.id)
        // 面包应从饼干糕点拆出
        assertEquals("bread", BuyGuideLibrary.match("全麦吐司面包")?.id)
        assertEquals("biscuit", BuyGuideLibrary.match("夹心饼干")?.id)
    }
}
