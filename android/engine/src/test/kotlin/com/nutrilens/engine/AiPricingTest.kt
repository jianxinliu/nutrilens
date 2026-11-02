package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Calendar
import java.util.TimeZone

class AiPricingTest {
    private fun beijing(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            clear(); set(y, m - 1, d, h, min)
        }.timeInMillis

    @Test
    fun peakHours_beijingWeekdays() {
        assertTrue(AiPricing.isPeak(beijing(2026, 11, 2, 10)))   // 周一 10:00
        assertTrue(AiPricing.isPeak(beijing(2026, 11, 2, 17, 59)))
        assertFalse(AiPricing.isPeak(beijing(2026, 11, 2, 12, 30)))
        assertFalse(AiPricing.isPeak(beijing(2026, 11, 2, 18)))
        assertFalse(AiPricing.isPeak(beijing(2026, 11, 1, 10)))  // 周日
    }

    @Test
    fun flashCost_peakAndIdle() {
        val u = AiUsage(requests = 1, promptTokens = 1_000_000, cacheHitTokens = 500_000, cacheMissTokens = 500_000, completionTokens = 1_000_000)
        // 高峰：0.5*0.04 + 0.5*2 + 1*8 = 9.02
        assertEquals(9.02, AiPricing.costYuan("deepseek-flash", true, u, beijing(2026, 11, 2, 10))!!, 1e-9)
        assertEquals(4.51, AiPricing.costYuan("deepseek-flash", true, u, beijing(2026, 11, 2, 20))!!, 1e-9)
    }

    @Test
    fun toolCalls_andMissingCacheSplit() {
        val u = AiUsage(requests = 1, promptTokens = 1000, completionTokens = 0, searchCalls = 2, fetchCalls = 1)
        // 没有命中拆分 → 全部按未命中：1000 * 2 / 1e6 = 0.002（高峰），检索 3 * 0.005
        assertEquals(0.002 + 0.015, AiPricing.costYuan("deepseek-chat", true, u, beijing(2026, 11, 2, 10))!!, 1e-9)
    }

    @Test
    fun unknownProvider_hasNoPrice() {
        assertNull(AiPricing.costYuan("gpt-4o-mini", false, AiUsage(promptTokens = 100), 0))
        assertEquals(27.0, AiPricing.rateFor("deepseek-v4-pro", true)!!.output, 1e-9)
    }
}
