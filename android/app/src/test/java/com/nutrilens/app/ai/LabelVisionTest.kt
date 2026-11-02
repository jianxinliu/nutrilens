package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Test

/** 产品名清洗规则：模型偶尔会把字段名、净含量、章节标题带进来。 */
class LabelVisionTest {

    @Test
    fun clean_keepsNormalName() {
        assertEquals("桃山皮凤梨味月饼", LabelVision.cleanProductName("桃山皮凤梨味月饼"))
    }

    @Test
    fun clean_stripsFieldLabelAndNetWeight() {
        assertEquals("歌帝梵黑巧克力", LabelVision.cleanProductName("产品名称：歌帝梵黑巧克力 净含量：60克"))
        assertEquals("酸种面包", LabelVision.cleanProductName("品名: 酸种面包，规格 400g"))
    }

    @Test
    fun clean_rejectsSectionHeadings() {
        assertEquals("", LabelVision.cleanProductName("营养成分表"))
        assertEquals("", LabelVision.cleanProductName("配料表"))
        assertEquals("", LabelVision.cleanProductName("  "))
        assertEquals("", LabelVision.cleanProductName("null"))
        assertEquals("", LabelVision.cleanProductName(null))
    }

    @Test
    fun clean_truncatesLongName() {
        val long = "超长产品名称".repeat(10)
        assertEquals(30, LabelVision.cleanProductName(long).length)
    }
}
