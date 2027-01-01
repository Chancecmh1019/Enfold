package com.enfold.studio.roadmap.checkpoints

internal enum class Phase { Ready, Active, Paused, Cancelled, Failed, Finished, Invalidated }
internal enum class Engine { Recognition, Speech, Organization }
internal data class Key(val id: String, val version: Long, val engine: Engine)
internal data class Work(
    val key: Key, val total: Int, val done: Int = 0, val phase: Phase = Phase.Ready,
    val generation: Long = 0, val attempts: Int = 0, val after: Long = 0, val schema: Int = 1,
) {
    init {
        require(total > 0 && done in 0..total && generation >= 0 && attempts in 0..3)
        require((done == total) == (phase == Phase.Finished))
    }
}
internal data class Budget(val availableSlots: Int, val batteryLow: Boolean, val storageLow: Boolean)
internal enum class Wait { Unsupported, State, Storage, Power, Capacity, Backoff, Eligible }

/** Pure transitions for one owner transaction. No scheduler or persistence. */
internal fun Work.reason(now: Long, budget: Budget): Wait = when {
    schema != 1 -> Wait.Unsupported
    phase != Phase.Ready -> Wait.State
    budget.storageLow -> Wait.Storage
    budget.batteryLow -> Wait.Power
    budget.availableSlots < 1 -> Wait.Capacity
    now < after -> Wait.Backoff
    else -> Wait.Eligible
}

internal fun Work.claim(now: Long, budget: Budget): Work =
    if (reason(now, budget) == Wait.Eligible)
        copy(phase = Phase.Active, generation = Math.addExact(generation, 1L)) else this

internal fun Work.progress(token: Long, version: Long, completed: Int): Work {
    if (schema != 1 || phase != Phase.Active || generation != token) return this
    if (key.version != version) return copy(phase = Phase.Invalidated)
    if (completed <= done || completed > total) return this
    return copy(done = completed, phase = if (completed == total) Phase.Finished else phase)
}

internal fun Work.interrupted(token: Long, now: Long): Work {
    if (schema != 1 || generation != token || phase != Phase.Active) return this
    val failures = attempts + 1
    return if (failures >= 3) copy(phase = Phase.Failed, attempts = 3)
        else copy(phase = Phase.Ready, attempts = failures, after = Math.addExact(now, 1000L shl attempts))
}

internal enum class Command { Pause, Resume, Cancel, Retry }
internal fun Work.control(command: Command): Work {
    if (schema != 1 || phase in setOf(Phase.Cancelled, Phase.Invalidated, Phase.Finished)) return this
    return when (command) {
        Command.Cancel -> copy(phase = Phase.Cancelled)
        Command.Pause -> if (phase == Phase.Active || phase == Phase.Ready) copy(phase = Phase.Paused) else this
        Command.Resume -> if (phase == Phase.Paused) copy(phase = Phase.Ready) else this
        Command.Retry -> if (phase == Phase.Failed) copy(phase = Phase.Ready, attempts = 0, after = 0) else this
    }
}
