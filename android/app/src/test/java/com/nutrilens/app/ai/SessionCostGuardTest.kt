package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCostGuardTest {

    @Test
    fun belowCap_noChange() {
        val g = SessionCostGuard(softCapYuan = 0.80)
        g.addCost(0.20)
        val base = AiSettings(webSearch = true, thinking = AiSettings.THINKING_HIGH)
        val (cfg, note) = g.guard(base)
        assertEquals(base, cfg)
        assertNull(note)
        assertFalse(g.didDegradeWeb())
    }

    @Test
    fun atSoftCap_disablesWebSearch() {
        val g = SessionCostGuard(softCapYuan = 0.80)
        g.addCost(0.85)
        val (cfg, note) = g.guard(AiSettings(webSearch = true, thinking = AiSettings.THINKING_HIGH))
        assertFalse(cfg.webSearch)
        assertEquals(AiSettings.THINKING_HIGH, cfg.thinking)
        assertNotNull(note)
        assertTrue(note!!.contains("关闭联网"))
        assertTrue(g.didDegradeWeb())
    }

    @Test
    fun atHighCap_alsoLowersThinking() {
        val g = SessionCostGuard(softCapYuan = 0.80)
        g.addCost(1.30) // >= 0.80 * 1.5
        val (cfg, note) = g.guard(AiSettings(webSearch = true, thinking = AiSettings.THINKING_MAX))
        assertFalse(cfg.webSearch)
        assertEquals(AiSettings.THINKING_LOW, cfg.thinking)
        assertTrue(note!!.contains("思考强度"))
        assertTrue(g.didDegradeThinking())
    }

    @Test
    fun clear_resetsSpentAndFlags() {
        val g = SessionCostGuard(softCapYuan = 0.5)
        g.addCost(1.0)
        g.guard(AiSettings(webSearch = true, thinking = AiSettings.THINKING_HIGH))
        g.clear()
        assertEquals(0.0, g.spent(), 1e-9)
        val (cfg, note) = g.guard(AiSettings(webSearch = true, thinking = AiSettings.THINKING_HIGH))
        assertTrue(cfg.webSearch)
        assertNull(note)
    }
}
