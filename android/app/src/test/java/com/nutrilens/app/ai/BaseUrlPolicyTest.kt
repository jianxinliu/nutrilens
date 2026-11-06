package com.nutrilens.app.ai

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BaseUrlPolicyTest {

    @Test
    fun httpsIsAlwaysAllowed() {
        assertNull(BaseUrlPolicy.validate("https://api.deepseek.com/v1"))
    }

    @Test
    fun bareHostIsTreatedAsHttps() {
        assertNull(BaseUrlPolicy.validate("api.deepseek.com/v1"))
    }

    @Test
    fun httpOnLoopbackAndLanIsAllowed() {
        assertNull(BaseUrlPolicy.validate("http://127.0.0.1:11434"))
        assertNull(BaseUrlPolicy.validate("http://localhost:1234/v1"))
        assertNull(BaseUrlPolicy.validate("http://192.168.1.5:11434/v1"))
        assertNull(BaseUrlPolicy.validate("http://10.0.2.2:8080"))
    }

    @Test
    fun httpOnPublicHostIsRejected() {
        assertNotNull(BaseUrlPolicy.validate("http://api.example.com/v1"))
        assertNotNull(BaseUrlPolicy.validate("http://8.8.8.8/v1"))
    }

    @Test
    fun invalidAddressIsRejected() {
        assertNotNull(BaseUrlPolicy.validate(""))
        assertNotNull(BaseUrlPolicy.validate("ftp://example.com/v1"))
        assertNotNull(BaseUrlPolicy.validate("https://"))
    }
}
