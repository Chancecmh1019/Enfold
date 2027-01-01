package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrDifferenceTest {
    @Test fun findsOnlyTheChangedSpan() {
        assertNull(ocrDifference("相同", "相同"))
        assertEquals("晚" to "早", ocrDifference("星期一晚上集合", "星期一早上集合"))
        assertEquals("" to "跟我", ocrDifference("回去", "跟我回去"))
    }
}
