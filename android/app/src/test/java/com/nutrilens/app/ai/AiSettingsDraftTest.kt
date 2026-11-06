package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class AiSettingsDraftTest {

    @Test
    fun draftKeepsFieldsNotEditedOnThePage() {
        val base = AiSettings(
            provider = "deepseek",
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "k",
            model = "m",
            customPrompt = "你是营养师，先给结论",
            showThinking = true,
            answerStyle = AiSettings.STYLE_CONCISE
        )

        val draft = draftAiSettings(
            base = base,
            provider = "deepseek",
            baseUrl = " https://api.deepseek.com/v1 ",
            apiKey = " k ",
            model = " m ",
            temperature = 0.3,
            maxTokens = 4000,
            thinking = AiSettings.THINKING_LOW,
            webSearch = true,
            aiRecognition = true,
            language = AiSettings.LANG_AUTO,
            showThinking = true,
            answerStyle = AiSettings.STYLE_CONCISE
        )

        assertEquals("你是营养师，先给结论", draft.customPrompt)
        assertEquals("https://api.deepseek.com/v1", draft.baseUrl)
        assertEquals("k", draft.apiKey)
        assertEquals("m", draft.model)
    }

    @Test
    fun draftClampsNumbers() {
        val base = AiSettings()
        val low = draftAiSettings(
            base, "p", "u", "k", "m", -1.0, 1, AiSettings.THINKING_LOW, true, true,
            AiSettings.LANG_AUTO, false, AiSettings.STYLE_BALANCED
        )
        assertEquals(0.0, low.temperature, 0.0)
        assertEquals(256, low.maxTokens)

        val high = draftAiSettings(
            base, "p", "u", "k", "m", 5.0, 100_000, AiSettings.THINKING_LOW, true, true,
            AiSettings.LANG_AUTO, false, AiSettings.STYLE_BALANCED
        )
        assertEquals(2.0, high.temperature, 0.0)
        assertEquals(64_000, high.maxTokens)
    }
}
