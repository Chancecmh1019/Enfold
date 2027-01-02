package com.enfold.studio

import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// Host-only bridge. Use the Android JNI translation unit and the app's Kotlin sources.
object LocalSummary {
    const val inputLimit = 720
    external fun nativeBuildInfo(): String
    external fun nativeSummarize(
        path: String, prompt: ByteArray, cancelled: AtomicBoolean, lineCount: Int,
        structured: Boolean, prependBos: Boolean, modelReady: Runnable, budgetMs: Long, telemetry: LongArray, coverageMask: Int,
    ): ByteArray?
}

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
private fun JSONArray.ints() = (0 until length()).map { getInt(it) }

/** Translate the old app's possibly joined or clipped evidence by source-span overlap. */
private fun legacyMapping(source: String, raw: List<JSONObject>, excerpts: List<String>): List<List<Int>> {
    var offset = 0
    val spans = raw.map {
        val start = offset
        offset += it.getString("text").length + 1
        Triple(start, offset - 1, it.getInt("id"))
    }
    var previousEnd = 0
    return excerpts.map { excerpt ->
        val forward = source.indexOf(excerpt, previousEnd)
        val start = if (forward >= 0) forward else source.indexOf(excerpt)
        if (start < 0) emptyList() else {
            val end = start + excerpt.length
            previousEnd = end
            spans.filter { (l, r, _) -> r > start && l < end }.map { it.third }
        }
    }
}

private val timingFields = listOf(
    "optimized", "cpu_backend", "threads", "load_us", "prompt_tokens", "prefill_us",
    "first_token_us", "generated_tokens", "generation_us", "native_total_us", "status_code",
    "context_us", "prefilled_tokens",
)

fun main(args: Array<String>) {
    require(args.size in 5..6) {
        "Usage: OrganizerBenchmark fixture.json weights.gguf JNI.so rows.jsonl old,zh,en,zh-example [limit]"
    }
    val (fixture, weights, library, resultPath, variantList) = args
    val variants = variantList.split(',')
    require(variants.isNotEmpty() && variants.distinct() == variants &&
        variants.all { it in listOf("old", "zh", "en", "zh-example") })
    val cases = JSONObject(File(fixture).readText()).getJSONArray("cases").objects()
    val offset = System.getenv("ENFOLD_BENCH_OFFSET")?.toInt() ?: 0
    require(offset in cases.indices)
    val tested = cases.drop(offset).take(args.getOrNull(5)?.toInt() ?: cases.size)
    require(tested.isNotEmpty() && tested.size <= cases.size)
    val results = File(resultPath)
    check(!results.exists()) { "Refusing to overwrite result file" }
    System.load(File(library).absolutePath)
    System.err.println(LocalSummary.nativeBuildInfo())
    results.bufferedWriter().use { writer ->
        for (case in tested) {
            val id = case.getString("id")
            val kind = case.getString("inputKind")
            val raw = case.getJSONArray("lines").objects()
            require(raw.map { it.getInt("id") } == (1..raw.size).toList())
            val source = raw.joinToString("\n") { it.getString("text") }
            val geometry = if (kind == "note") null else raw.map { line ->
                val box = line.optJSONArray("bbox")?.ints()
                OrganizerOcrLine(line.getString("text"), line.getInt("block"), line.getInt("id") - 1,
                    box?.get(0), box?.get(1), box?.get(2), box?.get(3))
            }
            for (variant in variants) {
                val started = System.nanoTime()
                val structured = variant != "old"
                val legacy = if (structured) null else RecoveredOrganizer.prepare(source)
                val prepared = if (structured) {
                    OrganizerSignals.prepare(source, if (kind == "screenshot") "screenshot.png" else null,
                        kind != "note", geometry, LocalDate.of(2027, 1, 1))
                } else null
                val mapping = if (legacy == null) prepared!!.lines.map(OrganizerLine::sourceIds)
                    else legacyMapping(source, raw, legacy.excerpts)
                val gated = prepared?.abstain == true
                val row = JSONObject().put("id", id).put("input_kind", kind).put("variant", variant)
                    .put("partial", prepared?.partial ?: legacy!!.partial).put("gated", gated)
                    .put("input_source_ids", JSONArray(mapping.map { JSONArray(it) }))
                    .put("prompt_lines", JSONArray(prepared?.lines?.map(OrganizerLine::text) ?: legacy!!.excerpts))
                val timing = LongArray(timingFields.size)
                var output: String? = null
                var selected = emptySet<Int>()
                var modelType: String? = null
                var valid = false
                var title: String? = null
                var state = "gate"
                if (!gated && mapping.isNotEmpty()) {
                    val prompt = if (structured)
                        StructuredPrompt.build(prepared!!.lines, variant != "en", variant == "zh-example")
                    else RecoveredOrganizer.prompt(legacy!!.excerpts, Locale.TAIWAN)
                    output = LocalSummary.nativeSummarize(
                        File(weights).absolutePath, prompt, AtomicBoolean(false), mapping.size, structured,
                        false, Runnable {}, 90_000, timing, 0,
                    )?.decodeToString(throwOnInvalidSequence = false)
                    state = if (output == null) "native_failure" else "invalid"
                    if (output != null) runCatching {
                        if (structured) {
                            val doc = OrganizedDoc.read(output, prepared!!.lines, Locale.TAIWAN, false)
                            selected = doc.sections.flatMap { it.items }.flatMap { it.sourceIds }.toSet()
                            modelType = doc.type.token
                            title = doc.title
                        } else {
                            val draft = RecoveredOrganizer.read(output, legacy!!.excerpts, Locale.TAIWAN)
                            val indexes = JSONObject(output).getJSONArray("highlights").ints()
                            selected = indexes.flatMap { mapping[it - 1] }.toSet()
                            title = draft.title
                        }
                    }.onSuccess { state = "ok"; valid = true }
                     .onFailure { row.put("parser_failure_class", it.javaClass.simpleName) }
                }
                val elapsed = (System.nanoTime() - started) / 1000L
                // Gold labels are accessed only after the candidate has finished.
                val gold = case.getJSONObject("gold")
                row.put("gold_type", gold.getString("type"))
                    .put("gold_abstain", gold.getBoolean("abstain"))
                    .put("gold_important_ids", gold.getJSONArray("importantLineIds"))
                    .put("selected_ids", JSONArray(selected.sorted()))
                    .put("state", state).put("valid", valid)
                    .put("abstained", gated || (valid && selected.isEmpty() && structured))
                    .put("title", title ?: JSONObject.NULL)
                    .put("type", modelType ?: JSONObject.NULL)
                    .put("raw_output", output ?: JSONObject.NULL)
                    .put("elapsed_us", elapsed)
                    .put("telemetry", if (gated) JSONObject.NULL else
                        JSONObject(timingFields.zip(timing.toList()).toMap()))
                writer.appendLine(row.toString())
                writer.flush()
                System.err.println("$id $variant $state ${(elapsed / 1000.0).roundToInt()} ms")
            }
        }
    }
}
