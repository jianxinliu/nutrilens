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
    fun summary_listsQuestionAnswerPairs() {
        val qs = listOf(
            AskQuestion("goal", "减脂节奏", "single", listOf("温和减脂", "较快")),
            AskQuestion("act", "活动量", "single", listOf("久坐", "运动"))
        )
        val text = AskQuestions.summary(qs, mapOf("goal" to "温和减脂"))
        assertTrue(text.startsWith("问答：\n"))
        assertEquals(3, text.split("\n").size) // 标题行 + 一行一个问题
        assertTrue(text.contains("减脂节奏 = 温和减脂"))
        assertTrue(text.contains("活动量 = 未答"))
        assertTrue(AskQuestions.summary(qs, emptyMap()).contains("未答"))
        assertTrue(text.indexOf("\n", text.indexOf("减脂节奏")) > 0)
    }

    @Test
    fun answerText_isPlainQaForModel() {
        val qs = listOf(AskQuestion("q", "一天吃几碗", "scale", min = 1, max = 5, unit = "碗"))
        assertEquals("问：一天吃几碗\n答：2 碗", AskQuestions.answerText(qs, mapOf("q" to "2")))
        assertTrue(AskQuestions.answerText(qs, emptyMap()).contains("没有回答"))
        assertTrue(AskQuestions.freeAnswerText(qs, "  一碗半  ").endsWith("一碗半"))
    }

    @Test
    fun parse_readsImportantFlag() {
        val qs = AskQuestions.parse(
            """{"questions":[{"id":"age","title":"你的年龄","type":"single","options":["18-29","30-44"],"important":true},
               {"id":"goal","title":"你的目标","type":"single","options":["减脂","增肌"]}]}"""
        )
        assertEquals(2, qs.size)
        assertTrue(qs[0].important)
        assertTrue(!qs[1].important)
        assertTrue(AskQuestions.SPEC.contains("important"))
    }

    @Test
    fun parse_supportsTextQuestion() {
        val qs = AskQuestions.parse(
            """{"questions":[{"id":"taste","title":"口味偏好","type":"text","hint":"例如清淡、爱辣"}]}"""
        )
        assertEquals(1, qs.size)
        assertEquals("text", qs[0].type)
        assertTrue(qs[0].options.isEmpty())
        assertTrue(AskQuestions.SPEC.contains("\"text\""))
        assertEquals("问：口味偏好\n答：清淡少油", AskQuestions.answerText(qs, mapOf("taste" to "清淡少油")))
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
