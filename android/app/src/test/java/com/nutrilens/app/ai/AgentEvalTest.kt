package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行为回归：回答格式、追问卡片、提示词约束。
 * 改提示词或卡片解析后跑这里，防止「自适应深度 + 可点卡片」的行为退化。
 */
class AgentEvalTest {

    // ---------- 卡片解析 ----------
    @Test
    fun cards_normalJson() {
        val (body, cards) = AgentPrompt.splitCards("结论一句话。\n<cards>[\"孩子能吃吗？\",\"一天吃多少？\",\"替代品\"]</cards>")
        assertEquals("结论一句话。", body)
        assertEquals(listOf("孩子能吃吗？", "一天吃多少？", "替代品"), cards)
    }

    @Test
    fun cards_absentGivesEmptyList() {
        val (body, cards) = AgentPrompt.splitCards("只有正文，没有卡片。")
        assertEquals("只有正文，没有卡片。", body)
        assertTrue(cards.isEmpty())
    }

    @Test
    fun cards_partialMarkerHiddenWhileStreaming() {
        val (body, cards) = AgentPrompt.splitCards("正文内容<car")
        assertEquals("正文内容", body)
        assertTrue(cards.isEmpty())
    }

    @Test
    fun cards_unclosedIgnored() {
        val (body, cards) = AgentPrompt.splitCards("正文\n<cards>[\"甲\",\"乙\"]")
        assertEquals("正文", body)
        assertTrue(cards.isEmpty())
    }

    @Test
    fun cards_brokenJsonFallsBackToSplitting() {
        val (_, cards) = AgentPrompt.splitCards("正文<cards>[\"孩子能吃吗？\",\"一天吃多少？\",]</cards>")
        assertTrue(cards.size >= 2)
        assertTrue(cards.contains("孩子能吃吗？"))
    }

    @Test
    fun cards_dedupAndCapAtSix() {
        val raw = (1..9).joinToString(",") { "\"问题$it\"" }
        val (_, cards) = AgentPrompt.splitCards("正文<cards>[$raw,\"问题1\"]</cards>")
        assertEquals(6, cards.size)
        assertEquals(cards.distinct(), cards)
    }

    @Test
    fun cards_emptyEntriesFiltered() {
        val (_, cards) = AgentPrompt.splitCards("正文<cards>[\"\",\"  \",\"有效问题\"]</cards>")
        assertEquals(listOf("有效问题"), cards)
    }

    // ---------- 多选问题合成 ----------
    @Test
    fun multi_singleQuestionUnchanged() {
        assertEquals("孩子能吃吗？", AgentPrompt.multiQuestion(listOf("孩子能吃吗？")))
    }

    @Test
    fun multi_multipleNumbered() {
        val q = AgentPrompt.multiQuestion(listOf("孩子能吃吗？", "一天吃多少？"))
        assertTrue(q.contains("1. 孩子能吃吗？"))
        assertTrue(q.contains("2. 一天吃多少？"))
        assertTrue(q.startsWith("请分别简要回答"))
    }

    // ---------- 提示词约束 ----------
    @Test
    fun prompt_usesAdaptiveDepth() {
        val p = AgentPrompt.SYSTEM_PROMPT
        assertTrue(p.contains("回答深度（自适应"))
        assertTrue(p.contains("300–450 字"))
        assertFalse(p.contains("一般不超过 150 字"))
        assertTrue(p.contains("全能营养健康顾问"))
        assertTrue(p.contains("饮食流派"))
        assertTrue(p.contains("健康生活方式"))
        assertTrue(p.contains("lookup_advisor_knowledge"))
    }

    @Test
    fun prompt_requiresCardsEveryAnswer() {
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains(AgentPrompt.CARDS_OPEN))
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("3–5 个"))
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("不要随手挑一个细节凑数"))
    }

    @Test
    fun prompt_noTablesOnPhone() {
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("不用 Markdown 表格"))
    }

    @Test
    fun prompt_forbidsFabrication() {
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("不得编造"))
    }

    @Test
    fun prompt_hasAuthoritativeSources() {
        listOf("膳食指南（2022）", "GB 28050", "GB 7718", "GB 2760-2024", "WHO").forEach {
            assertTrue("缺少权威依据：$it", AgentPrompt.SYSTEM_PROMPT.contains(it))
        }
    }

    @Test
    fun prompt_followsUserLanguage() {
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("## 语言"))
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("中文问就用中文"))
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("英文问就用英文"))
    }

    @Test
    fun prompt_limitsScopeToFoodAndHealth() {
        val p = AgentPrompt.SYSTEM_PROMPT
        listOf("编程", "政治", "歧视").forEach { assertTrue("缺少范围限制：$it", p.contains(it)) }
        assertTrue(p.contains("回答范围以饮食、营养、食品标签、食品安全与健康生活方式为主"))
    }

    @Test
    fun prompt_balancesRiskJudgement() {
        val p = AgentPrompt.SYSTEM_PROMPT
        assertTrue(p.contains("制造焦虑"))
        assertTrue(p.contains("不冤枉"))
        assertTrue(p.contains("部分氢化油"))
        assertTrue(p.contains("牛奶里的乳糖"))
    }

    @Test
    fun prompt_tellsModelToAskStructuredQuestions() {
        val p = AgentPrompt.SYSTEM_PROMPT
        assertTrue(p.contains("ask_user_question"))
        assertTrue(p.contains("单选/多选/滑块"))
    }

    @Test
    fun prompt_requiresMedicalBoundary() {
        assertTrue(AgentPrompt.SYSTEM_PROMPT.contains("诊断"))
    }

    @Test
    fun effective_defaultIsSystemPrompt() {
        assertTrue(AgentPrompt.effective("").startsWith(AgentPrompt.SYSTEM_PROMPT))
        assertTrue(AgentPrompt.effective("   ").startsWith(AgentPrompt.SYSTEM_PROMPT))
    }

    @Test
    fun effective_customWithoutCardsGetsRuleAppended() {
        val p = AgentPrompt.effective("你是营养师。")
        assertTrue(p.startsWith("你是营养师。"))
        assertTrue(p.contains(AgentPrompt.CARDS_OPEN))
    }

    @Test
    fun effective_customWithCardsLeftAlone() {
        val custom = "你是营养师。\n<cards>[\"a\",\"b\"]</cards>"
        assertTrue(AgentPrompt.effective(custom).startsWith(custom))
    }

    @Test
    fun languageRule_followsSetting() {
        assertTrue(AgentPrompt.effective("", AiSettings.LANG_ZH, "en").contains("一律用简体中文"))
        assertTrue(AgentPrompt.effective("", "en", "zh").contains("一律用英文"))
        val auto = AgentPrompt.effective("", AiSettings.LANG_AUTO, "en")
        assertTrue(auto.contains("英文"))
    }

    @Test
    fun requests_areShortAndSpecific() {
        assertTrue(AgentPrompt.NUTRITION_REQUEST.length < 120)
        assertTrue(AgentPrompt.NUTRITION_REQUEST.contains("营养成分表"))
        assertTrue(AgentPrompt.INGREDIENT_REQUEST.length < 120)
        assertTrue(AgentPrompt.INGREDIENT_REQUEST.contains("配料表"))
    }

    @Test
    fun capabilityNote_mentionsPhotoRuleWhenEnabled() {
        val cfg = com.nutrilens.app.data.AiSettings(
            provider = com.nutrilens.app.data.AiProviders.DEEPSEEK,
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "k",
            model = "deepseek-flash"
        )
        val note = AdvisorCapabilities.note(cfg, hasImage = true)
        assertTrue(note.isNotBlank())
        assertFalse(note.contains("不可用"))
    }
}
