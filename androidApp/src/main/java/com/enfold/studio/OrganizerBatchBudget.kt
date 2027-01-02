package com.enfold.studio

internal enum class OrganizerPassResult { DONE, CONTINUE, RETRY }

internal class OrganizerBatchYield : Exception()

/** Yield at a safe window boundary, only after this pass has advanced durable progress. */
internal class OrganizerBatchBudget(private val nowMillis: () -> Long) {
    private val started = nowMillis()
    private var completed = 0
    private var durable = true

    fun record(checkpointed: Boolean) {
        completed++
        durable = durable && checkpointed
    }

    fun shouldYield(): Boolean = completed > 0 && durable &&
        (completed >= 12 || nowMillis() - started >= 120_000)
}
