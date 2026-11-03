package com.nutrilens.app.vm

import com.nutrilens.engine.Analyzer
import com.nutrilens.engine.IngredientParser
import com.nutrilens.engine.LabelParser
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预置示例的文本必须能走通真实解析链路：
 * 未配置模型时，App 会用这些文本在本地解析出示例结果。
 */
class LabelSamplesTest {

    @Test
    fun nutritionSamplesParseOk() {
        LabelSamples.all.filter { !it.ingredient }.forEach { sample ->
            val analysis = Analyzer.analyze(LabelParser.parse(sample.text))
            assertTrue("示例「${sample.title}」应能解析出营养成分", analysis.ok)
            assertTrue("示例「${sample.title}」应解析出能量", analysis.per100.containsKey("energy"))
        }
    }

    @Test
    fun ingredientSampleParsesOk() {
        LabelSamples.all.filter { it.ingredient }.forEach { sample ->
            val analysis = IngredientParser.parse(sample.text)
            assertTrue("示例「${sample.title}」应能解析出配料", analysis.ok)
            assertTrue("示例「${sample.title}」应识别出至少 3 种配料", analysis.items.size >= 3)
        }
    }

    @Test
    fun everySampleHasBundledImageName() {
        LabelSamples.all.forEach { sample ->
            assertTrue("示例「${sample.title}」缺 asset 文件名", sample.asset.isNotBlank())
            assertTrue("示例「${sample.title}」缺演示文本", sample.text.isNotBlank())
        }
    }
}
