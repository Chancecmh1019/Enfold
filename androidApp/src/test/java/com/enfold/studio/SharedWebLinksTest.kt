package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedWebLinksTest {
    @Test fun extractsOnlyValidDistinctWebAddressesFromSharedReadingText() {
        assertEquals(
            listOf("https://example.test/read?q=one", "https://docs.example.test/wiki/A_(B)"),
            sharedWebLinks("原文 https://example.test/read?q=one，附件 (https://docs.example.test/wiki/A_(B)).\n" +
                "https://example.test/read?q=one\nhttps://name:pass@evil.test javascript:alert(1)").map { it.value },
        )
    }

    @Test fun acceptsAWholeAddressAndLimitsMixedResults() {
        assertEquals(listOf("https://example.test/#heading"), sharedWebLinks(" https://example.test/#heading ").map { it.value })
        assertEquals(1, sharedWebLinks("See https://one.test and https://two.test", limit = 1).size)
    }
}
