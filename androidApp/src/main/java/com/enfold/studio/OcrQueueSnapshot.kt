package com.enfold.studio

internal data class OcrQueueEntry(val id: String, val title: String, val ocrState: String)

internal data class OcrQueueSnapshot(
    val pending: List<OcrQueueEntry> = emptyList(),
    val failed: List<OcrQueueEntry> = emptyList(),
    val unprocessed: List<OcrQueueEntry> = emptyList(),
) {
    val pendingCount: Int get() = pending.size
}

internal fun summarizeOcrQueue(rows: Iterable<Capture>): OcrQueueSnapshot {
    val pending = mutableListOf<OcrQueueEntry>()
    val failures = mutableListOf<OcrQueueEntry>()
    val unprocessed = mutableListOf<OcrQueueEntry>()
    for (row in rows) {
        if (row.trashed || row.excluded || !row.canRecognize() || row.asset == null) continue
        val entry = OcrQueueEntry(row.id, row.title, row.ocrState)
        when (row.ocrState) {
            "queued" -> if (row.ocrTicket != null) pending.add(entry)
            "failed", "cancelled" -> failures.add(entry)
            "idle" -> unprocessed.add(entry)
        }
    }
    return OcrQueueSnapshot(pending, failures, unprocessed)
}
