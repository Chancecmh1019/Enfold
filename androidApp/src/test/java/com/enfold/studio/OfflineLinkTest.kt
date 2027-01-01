package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineLinkTest {
    @Test fun storesTheExactWebAddressAfterTrimmingOuterWhitespace() {
        val address = "https://example.org/a?item=two%20words#ref"
        assertEquals(OfflineLink(address, "example.org"), offlineLink("  $address  "))
    }

    @Test fun rejectsUnsupportedSchemesMisleadingCredentialsAndInvalidPorts() {
        listOf("javascript:alert(1)", "file:///sdcard/a", "ftp://example.org/",
            "https://account:password@example.org/", "https://example.org:65536/",
            "https://exa mple.org/", "https://example.org/\nsecond", "example.org",
            "https://example.org/" + "a".repeat(2049)).forEach { assertNull(it, offlineLink(it)) }
    }
}
