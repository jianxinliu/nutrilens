package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LabelParserAliasTest {

    private val header = """
        营养成分表
        项目 每100g NRV%
        能量 1200kJ 14%
        蛋白质 6.5g 11%
        脂肪 4.0g 7%
        碳水化合物 12.0g 4%
    """.trimIndent()

    @Test
    fun vitaminKLineIsNotTakenByPotassiumAlias() {
        // 「维生素K」里的 K 不能被钾的别名 k 命中，否则 25μg 会被换算成钾 0.025mg
        val p = LabelParser.parseNutritionLabel(
            header + "\n维生素K 25μg 31%\n钾 120mg 6%"
        )
        assertEquals(25.0, p.nutrients["vitaminK"] ?: -1.0, 0.001)
        assertEquals(120.0, p.nutrients["potassium"] ?: -1.0, 0.001)
    }

    @Test
    fun shortAsciiAliasesStillMatchAtWordBoundary() {
        val p = LabelParser.parseNutritionLabel(header + "\nCa 800mg 100%\nFe 15mg 100%")
        assertEquals(800.0, p.nutrients["calcium"] ?: -1.0, 0.001)
        assertEquals(15.0, p.nutrients["iron"] ?: -1.0, 0.001)
    }

    @Test
    fun potassiumOnItsOwnLineStillParses() {
        val p = LabelParser.parseNutritionLabel(header + "\nK 200mg 10%")
        assertEquals(200.0, p.nutrients["potassium"] ?: -1.0, 0.001)
    }
}
