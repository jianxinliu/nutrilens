package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultStarterAiTest {

    @Test
    fun parsesThreeQuestions() {
        val json = """{"questions":["「每日坚果」适合经常吃吗？","今天热量偏低，晚餐怎么安排？","减脂期加餐怎么选？"]}"""
        val list = ConsultStarterAi.parse(json)
        assertEquals(3, list.size)
        assertTrue(list[0].contains("每日坚果"))
    }

    @Test
    fun dropsTooShortOrTooLongAndDedupes() {
        val longQ = "这是一条明显超过四十个汉字的问题文案用来测试长度过滤是否生效需要再凑一些字啊啊啊啊啊啊"
        val json = """{"questions":["短","这是一条刚好长度的正常问题吗？","这是一条刚好长度的正常问题吗？","$longQ"]}"""
        val list = ConsultStarterAi.parse(json)
        assertEquals(1, list.size)
        assertEquals("这是一条刚好长度的正常问题吗？", list[0])
    }

    @Test
    fun extractsFromProseAndHandlesBadInput() {
        val text = "生成如下：{\"questions\":[\"点外卖怎么选更健康？\",\"晚餐吃什么不容易长胖？\",\"高血压挑食品要注意什么？\"]}"
        assertEquals(3, ConsultStarterAi.parse(text).size)
        assertTrue(ConsultStarterAi.parse(null).isEmpty())
        assertTrue(ConsultStarterAi.parse("").isEmpty())
    }

    @Test
    fun userTextIncludesContextWithoutInventing() {
        val t = ConsultStarterAi.userText(
            scanTitles = listOf("每日坚果"),
            mealCount = 1,
            mealKcal = 268,
            memoryTexts = listOf("目标：减脂"),
            recentConsultTitle = "全天热量",
            timeSlot = "晚餐"
        )
        assertTrue(t.contains("每日坚果"))
        assertTrue(t.contains("268"))
        assertTrue(t.contains("减脂"))
        assertTrue(t.contains("晚餐"))
    }
}
