package com.enfold.studio.roadmap.retrieval

import com.enfold.studio.Capture
import com.enfold.studio.CaptureStore
import com.enfold.studio.CaptureStoreTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class RetrievalTest {
    @get:Rule val folder = TemporaryFolder()
    private val today = LocalDate.of(2026, 12, 1)
    private val item = Capture("a", "text", "manual", 0, "", "", "𠮷牙醫 AX7", null, null, null)
    private fun hits(vararg rows: Capture) = retrieve(rows.toList(), Scope.Personal, today, "牙")

    @Test fun scopesAndInvalidation() {
        val work = item.copy(review = """{"zone":"work"}""")
        assertEquals(1, retrieve(listOf(work), Scope.Work, today, "牙").size)
        for (row in listOf(work, item.copy(excluded = true), item.copy(trashed = true),
                item.copy(review = """{"zone":"private"}"""), item.copy(review = """{"expires":"2026-11-30"}"""),
                item.copy(review = """{"expires":"bad"}"""), item.copy(text = "gone"))) {
            assertTrue(hits(row).isEmpty())
        }
        assertTrue(hits().isEmpty())
        assertEquals(Match(2, 3, "牙"), hits(item).single().matches.single())
    }

    @Test fun correctionAndTies() {
        val ocr = item.copy(text = null, ocrText = "錯誤", ocrCorrection = "牙")
        assertEquals(Evidence.OcrCorrection, hits(ocr).single().lane)
        assertTrue(retrieve(listOf(ocr), Scope.Personal, today, "錯").isEmpty())
        val other = item.copy(id = "b")
        assertEquals(listOf("b", "a"), hits(item, other).map { it.id })
        assertEquals(hits(item, other), hits(other, item))
        assertTrue(hits(item, item.copy(excluded = true)).isEmpty())
        assertTrue(hits(item.copy(text = "牙".repeat(8193))).isEmpty())
    }

    @Test fun conflictIsNotAnAnswer() {
        val rows = listOf(item.copy(text = "AX7 已取消"), item.copy(id = "b", text = "AX7 已確認"))
        assertEquals(2, retrieve(rows, Scope.Personal, today, "ax7").size)
        assertTrue(retrieve(rows, Scope.Personal, today, "AX7 價格").isEmpty())
        val hit = retrieve(listOf(item), Scope.Personal, today, "ax7 牙").single()
        assertEquals(Reason.AllTerms, hit.reason)
        assertEquals(listOf("AX7", "牙"), hit.matches.map { it.quote })
    }

    private data class Query(val group: String, val query: String, val ids: String = "")
    private val dev = listOf(Query("short", "牙", "c"), Query("short", "車票", "abfghijk"),
        Query("mixed", "ax7 台北", "ab"), Query("mixed", "報名 PDF", "d"), Query("conflict", "台北 AX7", "ab"),
        Query("quote", "請勿付款", "e"), Query("refusal", "付款完成"), Query("unrelated", "潛水"))
    private val holdout = listOf(Query("short", "會議", "lm"), Query("mixed", "gamma 紀錄", "l"),
        Query("unrelated", "展覽"))

    @Test fun frozenExperiment() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(folder.newFolder(), records) {}
        val corpus = listOf("車票 台北 AX7 已確認", "車票 台北 AX7 已取消", "牙醫 通知", "PDF 報名 截止", "請勿付款",
            "AX7 車票 台南", "車票 台中", "車票 台東", "車票 宜蘭", "車票 花蓮", "車票 高雄", "會議紀錄 Gamma", "會議草稿 Gamma")
            .mapIndexed { i, text -> item.copy(id = ('a' + i).toString(), created = i.toLong(), text = text) }
        corpus.forEach { records.updateOcr(it) }
        for ((name, queries) in listOf("dev" to dev, "holdout" to holdout)) {
            for (baseline in listOf(true, false)) {
                suspend fun search(q: String) = if (baseline) store.list(false, q).take(5).map { it.id }
                    else retrieve(corpus, Scope.Personal, today, q).map { it.id }
                val results = queries.associateWith { search(it.query) }
                val start = System.nanoTime()
                repeat(20) {
                    queries.forEach { check(results.getValue(it) == search(it.query)) }
                }
                val us = (System.nanoTime() - start) / 20000.0 / queries.size
                val positive = queries.filter { it.ids.isNotEmpty() }
                val negative = queries - positive.toSet()
                fun found(q: Query) = results.getValue(q).count { it.single() in q.ids }
                fun score(q: Query) = if (q.ids.isEmpty()) {
                    if (results.getValue(q).isEmpty()) 1.0 else 0.0
                } else found(q).toDouble() / q.ids.length
                val worst = queries.groupBy { it.group }.toSortedMap().mapValues { (_, group) ->
                    group.map(::score).average()
                }.minBy { it.value }
                println("$name baseline=$baseline recall=" + positive.map(::score).average() +
                    " precision=" + positive.map { found(it) / 5.0 }.average() +
                    " negatives=" + negative.map(::score).average() + " worst=$worst us=$us")
                assertTrue(positive.any { found(it) > 0 })
            }
        }
    }
}
