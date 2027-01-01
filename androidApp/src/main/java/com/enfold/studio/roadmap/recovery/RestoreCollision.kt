package com.enfold.studio.roadmap.recovery

import com.enfold.studio.Capture
import com.enfold.studio.reviewData

internal enum class Collision { New, Restricted, OriginalChanged, MetadataChanged, SameRecord }

/** Compare persisted capture fields only. Separate history streams and membership are outside this claim. */
internal fun classifyRestore(incoming: Capture, local: Capture?): Collision {
    require(local == null || local.id == incoming.id)
    if (listOfNotNull(incoming, local).any {
            it.trashed || it.excluded || runCatching {
                reviewData(it.review).optString("zone", "personal") !in setOf("personal", "work")
            }.getOrDefault(true)
        }) return Collision.Restricted
    if (local == null) return Collision.New
    if (incoming.kind != local.kind || incoming.asset != local.asset || incoming.text != local.text ||
        incoming.voiceAsset != local.voiceAsset) return Collision.OriginalChanged
    val normalized = incoming.copy(ocrTicket = local.ocrTicket, ocrAttempts = local.ocrAttempts, ocrState = local.ocrState)
    return if (normalized == local) Collision.SameRecord else Collision.MetadataChanged
}
