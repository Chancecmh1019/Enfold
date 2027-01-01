package com.enfold.studio.roadmap.checkpoints

import org.junit.Assert.*
import org.junit.Test

class CheckpointTest {
    private val ready = Work(Key("a", 1, Engine.Speech), total = 10)
    private val free = Budget(1, false, false)

    @Test fun resourceGates() {
        assertEquals(Wait.Power, ready.reason(0, free.copy(batteryLow = true)))
        assertEquals(Wait.Storage, ready.reason(0, free.copy(storageLow = true)))
        assertEquals(Wait.Capacity, ready.reason(0, free.copy(availableSlots = 0)))
        assertEquals(Wait.Unsupported, ready.copy(schema = 2).reason(0, free))
    }

    @Test fun pauseCancelAndLateCompletions() {
        val active = ready.claim(0, free).progress(1, 1, 3)
        assertEquals(active, active.claim(1, free))
        val paused = active.control(Command.Pause)
        assertEquals(paused, paused.progress(1, 1, 10))
        val resumed = paused.control(Command.Resume).claim(5, free)
        assertEquals(3, resumed.done)
        assertEquals(resumed, resumed.progress(1, 1, 10))
        assertEquals(Phase.Invalidated, resumed.progress(2, 2, 10).phase)
        val cancelled = resumed.control(Command.Cancel)
        assertEquals(cancelled, cancelled.progress(2, 1, 10))
        val finished = resumed.progress(2, 1, 10)
        assertEquals(Phase.Finished, finished.phase)
        assertEquals(finished, finished.progress(2, 1, 10))
    }

    @Test fun recoveryAndRetry() {
        val first = ready.claim(0, free).progress(1, 1, 5).interrupted(1, 100)
        assertEquals(Wait.Backoff, first.reason(1099, free))
        val next = first.claim(1100, free).interrupted(2, 1200)
        assertEquals(Wait.Backoff, next.reason(3199, free))
        val failed = next.claim(3200, free).interrupted(3, 3300)
        assertEquals(Phase.Failed, failed.phase)
        assertEquals(failed, failed.claim(9000, free))
        val retry = failed.control(Command.Retry).claim(9000, free)
        assertEquals(5, retry.done)
        assertEquals(Phase.Active, retry.phase)
        assertEquals(0, retry.attempts)
    }
}
