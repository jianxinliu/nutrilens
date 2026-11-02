package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AskQuestionsTest {

    @Test
    fun parse_singleMultiScale() {
        val args = """
            {"questions":[
              {"id":"goal","title":"你的目标是？","type":"single","options":["减脂","增肌","控血糖"]},
              {"id":"avoid","title":"有哪些忌口？","type":"multi","options":["乳制品","海鲜","坚果"]},
              {"id":"bowls","title":"一顿吃几碗？","type":"scale","min":1,"max":5,"unit":"碗"}
            ]}
        """.trimIndent()
        val qs = AskQuestions.parse(args)
        assertEquals(3, qs.size)
        assertEquals("single", qs[0].type)
        assertEquals(listOf("减脂", "增肌", "控血糖"), qs[0].options)
        assertEquals("multi", qs[1].type)
        assertEquals(1, qs[2].min)
        assertEquals(5, qs[2].max)
        assertEquals("碗", qs[2].unit)
    }

    @Test
    fun parse_ignoresInvalidEntries() {
        val args = """{"questions":[{"title":"","type":"single","options":["a"]},{"id":"x","title":"ok","type":"single","options":[]},{"id":"y","title":"类型不对","type":"weird","options":["a","b"]}]}"""
        val qs = AskQuestions.parse(args)
        assertEquals(1, qs.size)
        assertEquals("y", qs[0].id)
        assertEquals("single", qs[0].type)
    }

    @Test
    fun parse_badJsonReturnsEmpty() {
        assertTrue(AskQuestions.parse("not json").isEmpty())
        assertTrue(AskQuestions.parse("{}").isEmpty())
    }

    @Test
    fun answerJson_includesAnswerAndUnit() {
        val qs = listOf(
            AskQuestion("goal", "目标是？", "single", listOf("减脂", "增肌")),
            AskQuestion("bowls", "吃几碗？", "scale", min = 1, max = 5, unit = "碗")
        )
        val json = AskQuestions.answerJson(qs, mapOf("goal" to "减脂", "bowls" to "2"))
        assertTrue(json.contains("目标是？"))
        assertTrue(json.contains("减脂"))
        assertTrue(json.contains("2 碗"))
    }

    @Test
    fun answerJson_emptyTellsModelToProceed() {
        val json = AskQuestions.answerJson(emptyList(), emptyMap())
        assertTrue(json.contains("跳过"))
    }

    @Test
    fun spec_describesTool() {
        val spec = AskQuestions.SPEC
        assertTrue(spec.contains("ask_user_question"))
        assertTrue(spec.contains("single"))
        assertTrue(spec.contains("multi"))
        assertTrue(spec.contains("scale"))
    }
}
