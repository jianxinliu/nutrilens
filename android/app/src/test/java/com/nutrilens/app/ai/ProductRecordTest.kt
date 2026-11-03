package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductRecordTest {
    @Test
    fun roundTripsAllFieldsAndTexts() {
        val rec = ProductRecord(
            product = ProductInfo("桃山皮月饼", "某某食品有限公司", "GB/T 20980", "60g", "90天", "常温阴凉"),
            nutritionText = "能量 1000kJ\n蛋白质 5g",
            ingredientsRaw = "白砂糖，小麦粉，植物油"
        )
        val back = ProductRecord.decode(rec.encode())!!
        assertEquals(rec.product, back.product)
        assertEquals(rec.nutritionText, back.nutritionText)
        assertEquals(rec.ingredientsRaw, back.ingredientsRaw)
    }

    @Test
    fun malformedReturnsNull() {
        assertNull(ProductRecord.decode("not json"))
    }
}
