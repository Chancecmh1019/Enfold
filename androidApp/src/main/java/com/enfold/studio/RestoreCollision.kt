package com.enfold.studio

/** Aggregate preview categories only. No saved or incoming values are exposed. */
internal data class RestoreCollisions(
    val identical: Long = 0,
    val originalChanged: Long = 0,
    val metadataChanged: Long = 0,
    val restricted: Long = 0,
) {
    val total: Long get() = identical + originalChanged + metadataChanged + restricted
}

internal class RestoreCollisionCounter {
    private var identical = 0L
    private var originalChanged = 0L
    private var metadataChanged = 0L
    private var restricted = 0L

    /** Called only for an existing ID; may be unavailable to the preview. */
    fun add(incoming: Capture, local: Capture?) {
        if (local == null || !incoming.canCompare() || !local.canCompare()) {
            restricted++
            return
        }
        require(local.id == incoming.id)
        when {
            incoming.kind != local.kind || incoming.asset != local.asset || incoming.text != local.text ||
                incoming.voiceAsset != local.voiceAsset -> originalChanged++
            // Device-local OCR work is not part of the archive. History and memberships are separate.
            incoming.copy(ocrState = local.ocrState, ocrTicket = local.ocrTicket,
                ocrAttempts = local.ocrAttempts) == local -> identical++
            else -> metadataChanged++
        }
    }

    fun snapshot() = RestoreCollisions(identical, originalChanged, metadataChanged, restricted)
}

private fun Capture.canCompare(): Boolean = !trashed && !excluded && runCatching {
    reviewData(review).optString("zone", "personal") in setOf("personal", "work")
}.getOrDefault(false)
