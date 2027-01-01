package com.enfold.studio

import java.util.Locale

internal fun perfNow(): Long = System.nanoTime()
internal fun perfMs(start: Long): Long = (System.nanoTime() - start) / 1_000_000L
internal const val ENFOLD_PERF_TAG = "EnfoldPerf"

internal fun tokenRate(tokens: Long, micros: Long): String =
    if (tokens <= 0 || micros <= 0) "n/a"
    else String.format(Locale.ROOT, "%.2f", tokens * 1_000_000.0 / micros)

internal class InferenceTiming {
    val native = LongArray(13)
    var buildInfo: String? = null
    var invoked = false
    var copyMs = 0L
    var copied = false
    var queueMs = 0L
    var totalMs = 0L
    var result = "not_started"

    fun report(): String {
        val nativeResult = listOf("ok", "input", "load", "tokenize", "context",
            "prefill", "grammar", "decode", "timeout", "cancelled", "incomplete_output")
        return "LLM result=$result queue_ms=$queueMs copied=$copied copy_ms=$copyMs total_ms=$totalMs" +
            if (!invoked) "" else
                " optimized=${native[0] == 1L} backend=${if (native[1] == 1L) "CPU" else "unknown"}" +
                " threads=${native[2]} load_ms=${native[3] / 1000} context_ms=${native[11] / 1000}" +
                " prompt_tokens=${native[4]} prefilled_tokens=${native[12]} prefill_ms=${native[5] / 1000}" +
                " prefill_tok_s=${if (native[12] != native[4]) "n/a" else tokenRate(native[12], native[5])}" +
                " first_token_ms=${if (native[7] > 0) native[6] / 1000 else "n/a"}" +
                " generated_tokens=${native[7]} generation_tok_s=${tokenRate(native[7] - 1, native[8])}" +
                " native_ms=${native[9] / 1000} native_result=${nativeResult.getOrElse(native[10].toInt()) { "unknown" }}" +
                (buildInfo?.let { "\n$it" } ?: "")
    }
}

internal class OcrTiming {
    var sourceBytes = 0L
    var sourceSize = "n/a"
    var decodedSize = "n/a"
    var tileCount = 0
    var decodeMs = 0L
    var recognizeMs = 0L
    var databaseMs = 0L
    var lockWaitMs = 0L
    var totalMs = 0L
    var result = "not_started"
    fun report() = "OCR result=$result source_bytes=$sourceBytes source_size=$sourceSize" +
        " decoded_size=$decodedSize tiles_or_pages=$tileCount decode_ms=$decodeMs recognize_ms=$recognizeMs" +
        " database_ms=$databaseMs lock_wait_ms=$lockWaitMs total_ms=$totalMs"
}
