package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LabelCheckTest {

    private fun analyze(text: String) = Analyzer.analyze(LabelParser.parse(text))

    private val cocoa = """
        营养成分表
        项目 每100克 NRV%
        能量 1484千焦 18%
        蛋白质 21.9克 36%
        脂肪 17.2克 29%
        碳水化合物 9.1克 3%
        膳食纤维 40.1克 160%
        钠 22毫克 1%
        钾 2635毫克 132%
        铁 29.8毫克 199%
    """.trimIndent()

    private val beet = """
        营养成分表
        项目 每100克 NRV%
        能量 1309千焦 16%
        蛋白质 12.0克 20%
        脂肪 0克 0%
        -饱和脂肪 0.4克 2%
        碳水化合物 56.9克 19%
        -糖 47.0克
        膳食纤维 17.2克 69%
        钠 959毫克 48%
        铁 8.2毫克 55%
    """.trimIndent()

    private val godiva = """
        营养成分表
        项目 每100克 NRV%
        能量 2411kJ 29%
        蛋白质 7.6g 13%
        脂肪 39.5g 66%
        饱和脂肪 21.0g 105%
        碳水化合物 47.9g 16%
        糖 40.2g
        钠 85mg 4%
    """.trimIndent()

    @Test
    fun realLabels_noSevereIssues() {
        for ((name, t) in listOf("cocoa" to cocoa, "beet" to beet, "godiva" to godiva)) {
            val r = analyze(t)
            assertTrue(r.ok, name)
            assertFalse(r.hasSevereIssue, "$name: ${r.labelIssues}")
        }
    }

    @Test
    fun lostDecimalPoint_isSevere() {
        // 脂肪 39.5 读成 395
        val r = analyze(godiva.replace("39.5g 66%", "395g 66%"))
        assertTrue(r.hasSevereIssue, r.labelIssues.toString())
    }

    @Test
    fun childGreaterThanParent_isSevere() {
        val r = analyze(beet.replace("-糖 47.0克", "-糖 470克"))
        assertTrue(r.hasSevereIssue, r.labelIssues.toString())
    }

    @Test
    fun wrongEnergy_isSevere() {
        // godiva 本地 OCR 实际出错：能量读成 8
        val r = analyze(godiva.replace("2411kJ 29%", "8kJ 29%"))
        assertTrue(r.hasSevereIssue, r.labelIssues.toString())
    }

    @Test
    fun nrvMismatch_reported() {
        val r = analyze(cocoa.replace("钠 22毫克 1%", "钠 2200毫克 1%"))
        assertTrue(r.labelIssues.any { it.message.contains("钠") }, r.labelIssues.toString())
    }
}
