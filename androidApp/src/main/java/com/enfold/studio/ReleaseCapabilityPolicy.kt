package com.enfold.studio

internal data class ReleaseCapabilities(
    val canOrganize: Boolean,
    val canTranscribe: Boolean,
    val showDiagnostics: Boolean,
    val showOrganizationExperiment: Boolean,
) {
    fun mayGenerate(needsTranscript: Boolean): Boolean = canOrganize && (!needsTranscript || canTranscribe)

    fun mayRunBackground(needsTranscript: Boolean): Boolean =
        if (needsTranscript) canTranscribe else canOrganize

    companion object {
        val Unavailable = ReleaseCapabilities(false, false, false, false)

        fun from(buildType: String, organizerUsable: Boolean, speechUsable: Boolean) =
            ReleaseCapabilities(
                canOrganize = organizerUsable,
                canTranscribe = speechUsable,
                showDiagnostics = buildType == "debug" || buildType == "preview",
                showOrganizationExperiment = buildType == "preview" && organizerUsable,
            )
    }
}

internal fun ReleaseCapabilities.mayGenerate(row: Capture) =
    canOrganize && row.allowsOrganization() && mayGenerate(row.voiceSource() != null && row.transcript().isNullOrBlank())

/** An existing transcript can be corrected without loading any model. */
internal fun Capture.hasEditableTranscript(): Boolean = runCatching {
    if (!allowsTranscription()) false else reviewData(review).let { data ->
        listOf("asr", "transcript").any { !(data.opt(it) as? String).isNullOrBlank() }
    }
}.getOrDefault(false)
