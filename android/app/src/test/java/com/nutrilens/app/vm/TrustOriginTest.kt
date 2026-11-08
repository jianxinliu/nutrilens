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
                assertEquals(origin, TrustOrigin.fromStoredSource(TrustOrigin.toStoredSource(origin)))
            }
    }

    @Test
    fun legacyAndUnknownSourcesStayUnlabelled() {
        // 早期版本统一写 ai_review，分不清看图还是文字，不能猜成看图识别
        assertNull(TrustOrigin.fromStoredSource("ai_review"))
        assertNull(TrustOrigin.fromStoredSource("unknown"))
        assertNull(TrustOrigin.fromStoredSource(""))
        assertNull(TrustOrigin.fromStoredSource(null))
    }

    @Test
    fun historyReplayIsNotWrittenBackAsKnownSource() {
        assertEquals("unknown", TrustOrigin.toStoredSource(TrustOrigin.HISTORY))
        assertEquals("unknown", TrustOrigin.toStoredSource(null))
        assertNull(TrustOrigin.fromStoredSource(TrustOrigin.toStoredSource(TrustOrigin.HISTORY)))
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
