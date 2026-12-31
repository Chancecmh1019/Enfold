package com.enfold.studio

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LocaleParserIntegrityTest {
    private val captured = LocalDate.of(2027, 1, 2)

    @Test fun explicitPeriodsNeverBecomeMorningTimes() {
        listOf(
            "今天晚上7:30" to "19:30",
            "Today PM 7:00" to "19:00",
            "Today at 7:00 p.m." to "19:00",
            "明天下午3點" to "15:00",
            "明天晚上7點半" to "19:30",
            "明天晚上７：３０" to "19:30",
            "明天上午3點" to "03:00",
            "Tomorrow at 12:00 AM" to "00:00",
            "Tomorrow at 12:00 PM" to "12:00",
            "晚上7:30" to "19:30",
            "PM 7:00" to "19:00",
            "7:00 p.m." to "19:00",
            "下午3點" to "15:00",
            "晚上7點半" to "19:30",
            "早上8點" to "08:00",
            "清晨8點" to "08:00",
            "中午12點" to "12:00",
            "中午1點" to "13:00",
            "晚間10點" to "22:00",
            "Tomorrow 11:10 a.m." to "11:10",
            "明天晚上11點10分" to "23:10",
            "AM 07:00 PM" to null,
            "明天傍晚8:00" to null,
            "明天午夜12點" to null,
            "明天晚上12點" to null,
            "Tomorrow evening at 7:00" to null,
            "Today at 7:00 XM" to null,
            "Tomorrow 7:80" to null,
            "Today 24:00" to null,
        ).forEach { (input, expected) ->
            assertEquals(input, expected, LocaleParser.parse(input, captured).time?.toString())
        }
    }

    @Test fun handlesCivilDatesAndWeekdays() {
        listOf(
            "大後天" to "2027-01-05",
            "後天" to "2027-01-04",
            "明天" to "2027-01-03",
            "下週三" to "2027-01-06",
            "下星期五" to "2027-01-08",
            "115/01/15" to "2026-01-15",
            "民國 115 年 1 月 15 日" to "2026-01-15",
            "1月15日" to "2027-01-15",
            "日期：1/15" to "2027-01-15",
            "2027-01-15" to "2027-01-15",
            "民國115年1月15日" to "2026-01-15",
            "２０２７／０１／１５" to "2027-01-15",
            "1/15 下午3點" to "2027-01-15",
            "appointment on 1/15" to "2027-01-15",
            "next Friday" to "2027-01-08",
            "下禮拜天" to "2027-01-10",
            "today, 2027-01-02" to "2027-01-02",
            "2027-02-29" to null,
            "2028-02-29" to "2028-02-29",
            "2027/01-15" to null,
        ).forEach { (input, expected) ->
            assertEquals(input, expected, LocaleParser.parse(input, captured).date?.toString())
        }
    }

    @Test fun marksAnInferredYearWithoutChangingOriginalEvidence() {
        val input = "日期：１／１５ 下午３點"
        val inferred = LocaleParser.parse(input, captured)
        assertEquals("2027-01-15", inferred.date.toString())
        assertEquals("15:00", inferred.time.toString())
        assertTrue(inferred.requiresYearConfirmation)
        assertEquals("１／１５", input.substring(requireNotNull(inferred.span)))
        assertFalse(LocaleParser.parse("2027/01/15", captured).requiresYearConfirmation)
        assertTrue(LocaleParser.parse("Tomorrow at 19:00 or 20:00", captured).ambiguous)
    }

    @Test fun leavesAmbiguousOrNonCalendarAmountsBlank() {
        listOf(
            "明天或後天",
            "下週三或下週四",
            "明天9點或10點",
            "Today at 07:00 or 09:00",
            "Today at 7:00 p.m. or 8:00 p.m.",
            "版本 2027.01.15",
            "Release v2027.1.15",
            "分數 1/15",
            "比例 3/4",
            "Date-format-like ratio 2027/01/15",
            "1/15",
            "3/4",
            "http://example.invalid/2027/01/15",
            "aspect ratio 16:09",
            "16:09 aspect ratio",
            "on 1/2 cup of flour",
            "1/2 cup of flour",
            "build 2027.1.15b",
            "1/2:1",
            "2027/01/15/2",
            "下午3點或晚上8點",
        ).forEach { input ->
            val parsed = LocaleParser.parse(input, captured)
            assertNull(input, parsed.date)
            assertNull(input, parsed.time)
        }
    }
}
