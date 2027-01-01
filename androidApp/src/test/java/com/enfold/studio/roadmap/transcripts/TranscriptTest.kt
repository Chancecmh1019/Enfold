package com.enfold.studio.roadmap.transcripts

import com.enfold.studio.Capture
import com.enfold.studio.transcript
import org.junit.Assert.*
import org.junit.Test

class TranscriptTest {
    private val row = Capture("voice", "file", "file", 0, "", "", null, "voice.wav", "audio/wav", "asset",
        review = """{"asr":"[0–90 ms] raw","transcript":"edited"}""")

    @Test fun exactTimes() {
        val raw = "[0–90 ms] 𠮷屋\r\n[90–123 ms] 不轉寄\n"
        val spans = timedQuotes(raw, 123)!!
        assertEquals(listOf("𠮷屋", "不轉寄"), spans.map { raw.substring(it.start, it.end) })
        assertEquals(90L, spans.last().fromMs)
        assertNull(timedQuotes(raw, 122))
        assertNull(timedQuotes(raw.replace("90–123", "89–123"), 200))
        assertNull(timedQuotes("unrecognized\n$raw", 200))
        assertNull(timedQuotes("[10–10 ms] x", 200))
    }

    @Test fun timingMetadataDoesNotEnterTheTextReadBySearchOrActionExtraction() {
        val raw = row.copy(review = """{"asr":"[0–90 ms] 不轉寄\n[90–123 ms] 請保留 7 月 15 日"}""")
        assertEquals("不轉寄\n請保留 7 月 15 日", raw.transcript())
        assertEquals("edited", row.transcript())
        assertEquals("[0–90 ms] raw", TranscriptReview.open(raw.copy(review = """{"asr":"[0–90 ms] raw"}"""))
            ?.history(raw.copy(review = """{"asr":"[0–90 ms] raw"}"""))?.single()?.text)
    }

    @Test fun immutableCorrections() {
        val first = TranscriptReview.open(row)!!
        val second = first.edit(row, "new correction", 100)!!
        val third = second.edit(row, "another correction", 101)!!
        assertEquals(2, first.history(row)!!.size)
        assertFalse(third.history(row)!!.first().human)
        assertEquals(listOf("[0–90 ms] raw", "edited", "new correction", "another correction"),
            third.history(row)!!.map { it.text })
        assertNull(third.edit(row, "older", 99))
        assertNull(third.edit(row, "another correction", 102))
    }

    @Test fun staleOrRevoked() {
        val draft = TranscriptReview.open(row)!!
        for (changed in listOf(null, row.copy(asset = "other"), row.copy(review = """{"asr":"new"}"""),
                row.copy(trashed = true), row.copy(excluded = true),
                row.copy(review = """{"asr":"[0–90 ms] raw","transcript":"edited","zone":"private"}"""))) {
            assertNull(draft.history(changed))
            assertNull(draft.edit(changed, "new", 100))
        }
    }
}
