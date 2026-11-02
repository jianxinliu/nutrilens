package com.nutrilens.engine

import org.junit.jupiter.api.Test

/** TEMP: dump parse results of desktop OCR fixtures (deleted before handoff). */
class ZzDumpFixtures {
    private fun fx(n: String) = javaClass.getResource("/ocr/$n")?.readText()

    @Test
    fun dump() {
        val sb = StringBuilder()
        for (img in listOf("beet", "turmeric", "kale", "cocoa", "godiva", "mooncake", "tuna", "bread", "shrimp")) {
            for (g in listOf("rows", "cols")) {
                val t = fx("w2400_${img}_$g.txt") ?: continue
                val p = LabelParser.parse(t)
                val ing = IngredientParser.parse(t)
                sb.append("== $img/$g nut=${p.nutrients.size} q=${IngredientParser.quickScore(t)} ")
                sb.append(p.rows.joinToString(" ") { "${it.key}=${it.value}${it.unit}" + (if (it.fromFallback) "*" else "") })
                sb.append("\n   ING ok=${ing.ok} n=${ing.items.size}: ").append(ing.items.joinToString("|") { it.text }).append('\n')
            }
        }
        java.io.File("/tmp/fixture_dump.txt").writeText(sb.toString())
    }
}
