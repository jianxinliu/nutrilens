package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductRecordTest {
    @Test
    fun roundTripsAllFieldsAndTexts() {
        val rec = ProductRecord(
            product = ProductInfo("桃山皮月饼", "某某食品有限公司", "GB/T 20980", "60g", "90天", "常温阴凉"),
            nutritionText = "能量 1000kJ\n蛋白质 5g",
            ingredientsRaw = "白砂糖，小麦粉，植物油",
            review = "一般。糖偏高，偶尔吃即可。"
        )
        val back = ProductRecord.decode(rec.encode())!!
        assertEquals(rec.product, back.product)
        assertEquals(rec.nutritionText, back.nutritionText)
        assertEquals(rec.ingredientsRaw, back.ingredientsRaw)
        assertEquals(rec.review, back.review)
    }

    @Test
    fun legacyJsonWithoutReviewDecodesNull() {
        val legacy = """{"product":{"name":"纯牛奶","manufacturer":"","standardCode":"","netContent":"","shelfLife":"","storage":""},"nutritionText":"能量 100kJ","ingredientsRaw":"生牛乳"}"""
        val back = ProductRecord.decode(legacy)!!
        assertEquals("纯牛奶", back.product.name)
        assertNull(back.review)
        assertFalse(back.encode().contains("\"review\""))
    }

    @Test
    fun blankReviewIsOmittedOnEncode() {
        val rec = ProductRecord(
            product = ProductInfo("纯牛奶", "", "", "", "", ""),
            nutritionText = "能量 100kJ",
            ingredientsRaw = "生牛乳",
            review = "   "
        )
        assertFalse(rec.encode().contains("\"review\""))
        assertNull(ProductRecord.decode(rec.encode())!!.review)
    }

    @Test
    fun reviewWithQuotesAndNewlinesRoundTrips() {
        val rec = ProductRecord(
            product = ProductInfo("薯片", "", "", "", "", ""),
            nutritionText = "钠 600mg",
            ingredientsRaw = "马铃薯",
            review = "建议少买。\n含\"植脂末\"。"
        )
        val back = ProductRecord.decode(rec.encode())!!
        assertEquals(rec.review, back.review)
        assertTrue(back.encode().contains("review"))
    }

    @Test
    fun malformedReturnsNull() {
        assertNull(ProductRecord.decode("not json"))
    }
}
