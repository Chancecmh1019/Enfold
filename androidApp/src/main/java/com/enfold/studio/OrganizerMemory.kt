package com.enfold.studio

import java.time.LocalDate
import java.util.Locale
import com.enfold.studio.roadmap.eligibility.DefaultRule
import com.enfold.studio.roadmap.eligibility.Purpose
import com.enfold.studio.roadmap.eligibility.Verdict
import com.enfold.studio.roadmap.eligibility.Zone
import com.enfold.studio.roadmap.eligibility.eligibility

internal const val MAX_SAVED_MEMORIES = 8
internal const val MAX_MEMORY_CHARS = 120

internal enum class MemorySource(val keys: Set<String>) {
    Entered(setOf("entry")), Shared(setOf("share")), Photos(setOf("camera", "photo")), Files(setOf("file"));

    companion object {
        fun forKey(key: String): MemorySource? = entries.firstOrNull { key in it.keys }
    }
}

internal data class SavedMemory(val id: String, val text: String)
internal data class OrganizerMemory(
    val enabled: Boolean = true,
    val referencePinned: Boolean = true,
    val saved: List<SavedMemory> = emptyList(),
    val deadlinesFirst: Boolean = true,
    val referenceSources: Set<MemorySource> = emptySet(),
)

/** Apply explicit local consent to cross-item prompts, never to ordinary library access. */
internal fun mayReferenceForMemory(
    memory: OrganizerMemory, subject: Capture, candidate: Capture, today: LocalDate = LocalDate.now(),
): Boolean {
    if (!memory.enabled || !memory.referencePinned || memory.referenceSources.isEmpty() ||
        subject.id == candidate.id) return false
    val subjectData = runCatching { reviewData(subject.review) }.getOrNull() ?: return false
    val zone = when (subjectData.optString("zone", "personal")) {
        "personal" -> Zone.Personal
        "work" -> Zone.Work
        else -> return false
    }
    if (eligibility(subject, zone, Purpose.Memory, today, listOf(
            DefaultRule(Purpose.Memory, zone, true, captureId = subject.id),
        )) != Verdict.Allowed) return false
    val source = MemorySource.forKey(candidate.source) ?: return false
    if (source !in memory.referenceSources) return false
    val candidateData = runCatching { reviewData(candidate.review) }.getOrNull() ?: return false
    return candidateData.optBoolean("pin") &&
        eligibility(candidate, zone, Purpose.Memory, today, listOf(
            DefaultRule(Purpose.Memory, zone, true, source = candidate.source),
        )) == Verdict.Allowed
}

internal data class OrganizerReference(
    val id: String, val title: String, val zone: String, val pinned: Boolean,
    val excluded: Boolean, val trashed: Boolean, val expired: Boolean, val created: Long,
)

internal data class OrganizerContext(
    val preferences: List<String> = emptyList(),
    val relatedTitles: List<String> = emptyList(),
    val deadlinesFirst: Boolean = false,
    val spellings: List<String> = emptyList(),
) {
    val isEmpty get() = preferences.isEmpty() && relatedTitles.isEmpty()
}

private val memoryWords = Regex("""[\p{IsHan}]{2,}|[\p{L}\p{N}]{3,}""")
private fun memoryTerms(text: String): Set<String> = memoryWords.findAll(text.take(960).lowercase(Locale.ROOT))
    .flatMap { match ->
        if (match.value.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }) {
            match.value.windowed(2).asSequence()
        } else sequenceOf(match.value)
    }.take(240).toSet()

internal fun selectOrganizerContext(
    memory: OrganizerMemory, sessionOptOut: Boolean, subject: OrganizerReference,
    source: String, candidates: List<OrganizerReference>,
): OrganizerContext {
    if (!memory.enabled || sessionOptOut || subject.zone !in setOf("personal", "work") ||
        subject.excluded || subject.trashed) return OrganizerContext()
    val preferences = memory.saved.asSequence().map { it.text.trim().take(MAX_MEMORY_CHARS) }
        .filter(String::isNotBlank).distinct().take(MAX_SAVED_MEMORIES).toList()
    if (!memory.referencePinned) return OrganizerContext(preferences, deadlinesFirst = memory.deadlinesFirst)
    val query = memoryTerms(source + "\n" + subject.title)
    val matches = candidates.asSequence()
        .filter { it.id != subject.id && it.pinned && it.zone == subject.zone && !it.excluded && !it.trashed && !it.expired }
        .filter { it.title.isNotBlank() }
        .map { it to memoryTerms(it.title).count(query::contains) }
        .filter { (_, score) -> score >= 2 }
        .sortedWith(compareByDescending<Pair<OrganizerReference, Int>> { it.second }
            .thenByDescending { it.first.created }.thenBy { it.first.id })
        .map { it.first.title.take(80) }.distinct().take(2).toList()
    return OrganizerContext(preferences, matches, memory.deadlinesFirst)
}
