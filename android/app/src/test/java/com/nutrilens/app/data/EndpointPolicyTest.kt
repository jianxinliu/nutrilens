package com.nutrilens.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointPolicyTest {

    private val current = EndpointPolicy.Destination(
        provider = "deepseek",
        baseUrl = "https://api.deepseek.com/v1",
        model = "deepseek-flash",
        apiKey = "local-key"
    )

    @Test
    fun differentEndpointKeepsEveryLocalField() {
        val imported = EndpointPolicy.Destination(
            provider = "openai",
            baseUrl = "https://example.com/v1",
            model = "gpt-4o",
            apiKey = "backup-key"
        )

        val merged = EndpointPolicy.merge(current, imported)

        assertEquals("deepseek", merged.provider)
        assertEquals("https://api.deepseek.com/v1", merged.baseUrl)
        assertEquals("deepseek-flash", merged.model)
        assertEquals("local-key", merged.apiKey)
    }

    @Test
    fun sameEndpointAdoptsImportedProviderAndModel() {
        val imported = EndpointPolicy.Destination(
            provider = "deepseek",
            baseUrl = "https://api.deepseek.com/v1/",
            model = "deepseek-pro",
            apiKey = ""
        )

        val merged = EndpointPolicy.merge(current, imported)

        assertEquals("deepseek-pro", merged.model)
        assertEquals("deepseek", merged.provider)
        assertEquals("local-key", merged.apiKey)
    }

    @Test
    fun sameEndpointAdoptsImportedKeyWhenPresent() {
        val imported = current.copy(apiKey = "backup-key")

        assertEquals("backup-key", EndpointPolicy.merge(current, imported).apiKey)
    }

    @Test
    fun blankImportedNameFallsBackToLocal() {
        val imported = current.copy(provider = "", model = "  ")

        val merged = EndpointPolicy.merge(current, imported)

        assertEquals("deepseek", merged.provider)
        assertEquals("deepseek-flash", merged.model)
    }

    @Test
    fun blankLocalEndpointAdoptsImportedConfig() {
        val fresh = EndpointPolicy.Destination(
            provider = "off",
            baseUrl = "",
            model = "",
            apiKey = ""
        )
        val imported = current.copy(apiKey = "")

        val merged = EndpointPolicy.merge(fresh, imported)

        assertEquals("deepseek", merged.provider)
        assertEquals("https://api.deepseek.com/v1", merged.baseUrl)
        assertEquals("deepseek-flash", merged.model)
        assertEquals("", merged.apiKey)
    }

    @Test
    fun blankLocalEndpointKeepsLocalKeyWhenBackupHasNone() {
        val fresh = EndpointPolicy.Destination(
            provider = "off",
            baseUrl = "",
            model = "",
            apiKey = "local-key"
        )

        val merged = EndpointPolicy.merge(fresh, current.copy(apiKey = ""))

        assertEquals("local-key", merged.apiKey)
        assertEquals("https://api.deepseek.com/v1", merged.baseUrl)
    }

    @Test
    fun endpointComparisonIgnoresWhitespaceAndTrailingSlash() {
        assertTrue(EndpointPolicy.sameEndpoint(" https://a.com/v1/ ", "https://a.com/v1"))
        assertFalse(EndpointPolicy.sameEndpoint("https://a.com/v1", "https://a.com/v2"))
    }

    @Test
    fun endpointComparisonIgnoresHostCase() {
        assertTrue(EndpointPolicy.sameEndpoint("https://API.Example.com/v1", "https://api.example.com/v1"))
    }
}
