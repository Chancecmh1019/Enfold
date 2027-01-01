package com.enfold.studio.roadmap.eligibility

import com.enfold.studio.Capture
import com.enfold.studio.reviewData
import java.time.LocalDate

internal enum class Purpose { Analysis, Memory, Actions, Widget, Desktop }
internal enum class Zone { Personal, Work }
internal enum class Verdict { Allowed, Unavailable, WrongZone, Expired, Invalid, Denied, NeedsConsent }

internal data class DefaultRule(
    val purpose: Purpose, val zone: Zone, val allow: Boolean,
    val source: String? = null, val kind: String? = null, val captureId: String? = null,
)

/** Evaluate the current record on every read. Do not cache grants or feed model output into policy. */
internal fun eligibility(
    row: Capture?, zone: Zone, purpose: Purpose, today: LocalDate, defaults: List<DefaultRule>,
): Verdict {
    if (row == null || row.trashed || row.excluded) return Verdict.Unavailable
    val data = runCatching { reviewData(row.review) }.getOrNull() ?: return Verdict.Invalid
    if (data.optString("zone", "personal") != zone.name.lowercase()) return Verdict.WrongZone
    val expiry = data.optString("expires")
    if (expiry.isNotEmpty()) {
        val date = runCatching { LocalDate.parse(expiry) }.getOrNull() ?: return Verdict.Invalid
        if (date < today) return Verdict.Expired
    }
    val rules = defaults.filter {
        it.zone == zone && it.purpose == purpose && (it.kind == null || it.kind == row.kind) &&
            (it.source == null || it.source == row.source) && (it.captureId == null || it.captureId == row.id)
    }
    if (rules.any { !it.allow }) return Verdict.Denied
    if (rules.isEmpty()) return Verdict.NeedsConsent
    if (purpose == Purpose.Desktop && data.opt("mcp") != true) return Verdict.NeedsConsent
    if (purpose == Purpose.Widget && rules.none { it.captureId == row.id }) return Verdict.NeedsConsent
    return Verdict.Allowed
}
