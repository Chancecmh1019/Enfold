package com.enfold.studio

import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderLedgerTest {
    @Test fun eightConcurrentWritersRestoreEightHundredUniqueRequests() {
        var persisted = ""
        val ledger = ReminderLedger({ persisted = it })
        val workers = Executors.newFixedThreadPool(8)
        try {
            val jobs = (0 until 8).map { worker ->
                workers.submit {
                    repeat(100) { offset ->
                        val id = worker * 100 + offset
                        check(ledger.put(Reminder("capture-$id", id.toLong() + 1)))
                        check(ledger.put(Reminder("capture-$id", id.toLong() + 1)))
                    }
                }
            }
            jobs.forEach { it.get() }
        } finally {
            workers.shutdownNow()
        }

        assertFalse(ledger.enabled)
        assertEquals(800, ledger.due(800, 1000).size)
        assertEquals(1L, ledger.earliest())
        val recovered = ReminderLedger({}, persisted)
        assertEquals(ledger.due(800, 1000), recovered.due(800, 1000))
        assertEquals((1L..800L).toList(), recovered.due(800, 1000).map(Reminder::dueAt))
    }

    @Test fun capacityDoesNotDropExistingWorkAndReplacementDoesNotTakeAnotherSlot() {
        val ledger = ReminderLedger({}, capacity = 2048)
        repeat(2048) { assertTrue(ledger.put(Reminder("capture-$it", 100L - it))) }
        assertFalse(ledger.put(Reminder("new-capture", 100L)))
        assertTrue(ledger.put(Reminder("capture-5", 300L)))
        assertEquals(300L, ledger.get("capture-5")?.dueAt)
        ledger.cancel(setOf("capture-0", "capture-3"))
        assertNull(ledger.get("capture-0"))
        assertNull(ledger.get("capture-3"))
        assertTrue(ledger.put(Reminder("new-capture", 100L)))
    }

    @Test fun pauseAndCancellationPersistWithoutRemovingOtherRequests() {
        var disk = ""
        val ledger = ReminderLedger({ disk = it })
        ledger.put(Reminder("first", 100L))
        ledger.put(Reminder("second", 200L))
        ledger.setEnabled(true)
        var recovered = ReminderLedger({}, disk)
        assertTrue(recovered.enabled)
        assertEquals(listOf(Reminder("first", 100)), recovered.due(150, 30))
        ledger.setEnabled(false)
        ledger.cancel(setOf("first"))
        recovered = ReminderLedger({}, disk)
        assertFalse(recovered.enabled)
        assertNull(recovered.get("first"))
        assertEquals(200L, recovered.earliest())
    }

    @Test fun failedWriteDoesNotClaimRevisionOrCancellation() {
        var fail = false
        var disk = ""
        val ledger = ReminderLedger({
            if (fail) throw IOException("simulated write error")
            disk = it
        })
        ledger.put(Reminder("capture", 100L))
        fail = true
        assertTrue(runCatching { ledger.put(Reminder("capture", 200L)) }.isFailure)
        assertTrue(runCatching { ledger.cancel(setOf("capture")) }.isFailure)
        assertTrue(runCatching { ledger.setEnabled(true) }.isFailure)
        assertEquals(100L, ledger.earliest())
        assertEquals(100L, ReminderLedger({}, disk).earliest())
        assertFalse(ledger.enabled)
    }

    @Test fun parsesBilingualRequestsWithoutGuessingTheDateOrTakingInstructionsFromText() {
        val clock = Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"), ZoneId.of("Asia/Taipei"))
        val valid = mapOf(
            "remind me in 2 hours" to "2027-01-01T05:00:00Z",
            "2 小時後提醒我" to "2027-01-01T05:00:00Z",
            "明天晚上7點半提醒我" to "2027-01-02T11:30:00Z",
            "提醒我 2027-01-05 09：30" to "2027-01-05T01:30:00Z",
            "remind me at 2027-01-05 09:30" to "2027-01-05T01:30:00Z",
        )
        for ((input, expected) in valid) {
            assertEquals(input, Instant.parse(expected).toEpochMilli(), ReminderRequest.parse(input, clock))
        }
        for (text in listOf("明天", "下週三 12:30", "1/5 09:30", "2027-02-29 09:30",
                "2027-01-01 08:00", "remind me in 0 minutes", "Article: remind me in 3 hours",
                "2027-01-05 09:30 or 10:00", "明天早上13點提醒我", "2030-01-05 09:30")) {
            assertNull(text, ReminderRequest.parse(text, clock))
        }
    }

    @Test fun validatesFormalJapaneseAndKoreanRequestsWithoutUsingCapturedText() {
        val clock = Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"), ZoneId.of("Asia/Taipei"))
        val valid = mapOf(
            "2時間後に通知してください。" to 120,
            "5分後にリマインドしてください" to 5,
            "1日後に通知してください" to 1440,
            "2시간 후에 알려 주세요." to 120,
            "5분 후에 알려주세요" to 5,
            "1일 후에 알려 주세요" to 1440,
        )
        valid.forEach { (input, minutes) ->
            assertEquals(input, clock.millis() + minutes * 60_000L, ReminderRequest.parse(input, clock))
        }
        listOf(
            "明日通知してください", "2時間か3時間後に通知してください", "0分後に通知してください",
            "내일 알려 주세요", "2시간 후에 알려 주세요 또는 3시간", "0분 후에 알려 주세요",
            "메모: 2시간 후에 알려 주세요", "2시간 후에 알려 주세요\n또는 3시간",
            "2시간 후에 알려 주세요" + " ".repeat(150),
        ).forEach { assertNull(it, ReminderRequest.parse(it, clock)) }
    }

    @Test fun rejectsNonexistentAndRepeatedWallTimes() {
        val clock = Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"), ZoneId.of("America/New_York"))
        assertNull(ReminderRequest.parse("2027-03-14 02:30", clock))
        assertNull(ReminderRequest.parse("2027-11-07 01:30", clock))
    }
}
