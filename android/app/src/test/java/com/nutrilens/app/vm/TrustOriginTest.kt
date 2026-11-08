package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrustOriginTest {

    @Test
    fun eachKnownSourceRoundTrips() {
        TrustOrigin.values()
            .filter { it != TrustOrigin.HISTORY }
            .forEach { origin ->
                assertEquals(origin, TrustOrigin.fromMealSource(TrustOrigin.toMealSource(origin)))
            }
    }

    @Test
    fun legacyAndUnknownSourcesStayUnlabelled() {
        // 早期版本统一写 ai_review，分不清看图还是文字，不能猜成看图识别
        assertNull(TrustOrigin.fromMealSource("ai_review"))
        assertNull(TrustOrigin.fromMealSource("unknown"))
        assertNull(TrustOrigin.fromMealSource(""))
        assertNull(TrustOrigin.fromMealSource(null))
    }

    @Test
    fun historyReplayIsNotWrittenBackAsKnownSource() {
        assertEquals("unknown", TrustOrigin.toMealSource(TrustOrigin.HISTORY))
        assertEquals("unknown", TrustOrigin.toMealSource(null))
        assertNull(TrustOrigin.fromMealSource(TrustOrigin.toMealSource(TrustOrigin.HISTORY)))
    }

    @Test
    fun badgeTextAlwaysCarriesTheDisclaimer() {
        TrustOrigin.values().forEach { origin ->
            assertEquals("${origin.label} · 仅供参考", origin.badgeText)
        }
    }

    @Test
    fun labelsAreDistinctSoUsersCanTellSourcesApart() {
        val labels = TrustOrigin.values().map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }
}
