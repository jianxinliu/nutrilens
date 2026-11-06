package com.nutrilens.app.ai

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UrlPolicyTest {

    @Test
    fun acceptsPublicHttpAndHttps() {
        assertNull(UrlPolicy.validate("https://www.who.int/news-room/fact-sheets/detail/salt-reduction"))
        assertNull(UrlPolicy.validate("http://example.com/a?b=1"))
    }

    @Test
    fun rejectsNonHttpSchemes() {
        assertNotNull(UrlPolicy.validate("ftp://example.com/a"))
        assertNotNull(UrlPolicy.validate("javascript:alert(1)"))
        assertNotNull(UrlPolicy.validate("/etc/passwd"))
    }

    @Test
    fun rejectsLoopbackAndPrivateHosts() {
        assertNotNull(UrlPolicy.validate("http://localhost:8080/v1"))
        assertNotNull(UrlPolicy.validate("http://127.0.0.1/v1"))
        assertNotNull(UrlPolicy.validate("http://192.168.1.10/admin"))
        assertNotNull(UrlPolicy.validate("http://10.0.0.5/"))
        assertNotNull(UrlPolicy.validate("http://172.20.1.1/"))
    }

    @Test
    fun rejectsCredentialsInUrl() {
        assertNotNull(UrlPolicy.validate("https://user:" + "secret" + "@example.com/a"))
    }

    @Test
    fun rejectsEmptyAndMalformed() {
        assertNotNull(UrlPolicy.validate(""))
        assertNotNull(UrlPolicy.validate("http://"))
    }
    @Test
    fun authorityDomainsThatStartWithFdaFccAreNotTreatedAsIpv6() {
        assertNull(UrlPolicy.validate("https://www.fda.gov/food/nutrition"))
        assertNull(UrlPolicy.validate("https://fcc.gov/x"))
        assertNull(UrlPolicy.validate("https://fdc.nal.usda.gov/x"))
    }

    @Test
    fun ipv6PrivateAddressIsRejected() {
        assertNotNull(UrlPolicy.validate("http://[fd00::1]/"))
        assertNotNull(UrlPolicy.validate("http://[::1]/"))
    }
}
