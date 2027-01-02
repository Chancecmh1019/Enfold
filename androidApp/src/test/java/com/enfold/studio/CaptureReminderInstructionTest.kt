package com.enfold.studio

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureReminderInstructionTest {
    private val clock = Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"), ZoneId.of("Asia/Taipei"))

    @Test fun schedulesOnlyAnExplicitCommandFromTheOptionalNote() {
        val valid = mapOf(
            "交回報名表\n2 小時後提醒我" to "2027-01-01T05:00:00Z",
            "請提醒我：明天下午３點" to "2027-01-02T07:00:00Z",
            "今天晚上7：30提醒我" to "2027-01-01T11:30:00Z",
            "大後天19:10提醒我" to "2027-01-04T11:10:00Z",
            "Please remind me in 2 hours." to "2027-01-01T05:00:00Z",
            "明天下午3點提醒我交作業" to "2027-01-02T07:00:00Z",
            "請提醒我明天下午3點寄出文件" to "2027-01-02T07:00:00Z",
            "Remind me in 2 hours to send the document" to "2027-01-01T05:00:00Z",
            "２時間後に通知してください。" to "2027-01-01T05:00:00Z",
            "2시간 후에 알려 주세요." to "2027-01-01T05:00:00Z",
        )
        valid.forEach { (note, due) ->
            assertEquals(note, CaptureReminderInstruction.At(Instant.parse(due).toEpochMilli()),
                ReminderRequest.fromCaptureNote(note, "", clock))
        }
    }

    @Test fun capturedOrSharedContentDoesNotScheduleARequest() {
        listOf(
            "" to "",
            "Meeting at 11:30 on 2027-01-03" to "",
            "2 小時後" to "",
            "2027-01-02 12:30" to "",
            "不要提醒我 2 小時後" to "",
            "原文寫了：提醒我 2 小時後" to "",
            "Remind me in 2 hours\nMy new note" to "Remind me in 2 hours.",
            "請提醒我：明天下午3點\n補上自己的附註" to "請提醒我：明天下午３點",
        ).forEach { (note, imported) ->
            assertEquals(note, CaptureReminderInstruction.None, ReminderRequest.fromCaptureNote(note, imported, clock))
        }
    }

    @Test fun neverGuessesBetweenDatesTimesOrCommands() {
        listOf(
            "提醒我",
            "remind me tomorrow",
            "明天7:30提醒我",
            "提醒我 2027-01-02 09:30 或 10:30",
            "提醒我 2027-01-02 09:30\n或下午再提醒",
            "2 小時後提醒我\n5 小時後提醒我",
            "明天晚上12點提醒我",
            "早上9點提醒我",
            "請提醒我：2027-01-01 08:00",
            "remind me in 367 days",
            "提醒我明天下午3點或5點交作業",
            "今天晚上7:30提醒我改到明天晚上",
            "remind me in 2 hours to send it at 5 pm instead",
        ).forEach { note ->
            assertEquals(note, CaptureReminderInstruction.Unclear, ReminderRequest.fromCaptureNote(note, "", clock))
        }
    }
}
