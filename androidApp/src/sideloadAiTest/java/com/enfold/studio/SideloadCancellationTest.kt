package com.enfold.studio

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SideloadCancellationTest {
    @get:Rule val temporary = TemporaryFolder()

    private class QueuedDispatcher : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.addLast(block)
        }
        fun drain() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    @Test fun cancelBeforeWorkerStartsClearsPendingAndAllowsRetry() = runBlocking {
        val queue = QueuedDispatcher()
        val directory = temporary.newFolder()
        val delivery = SideloadAiDelivery(directory, queue)
        val pack = PlayOrganizerPack.GraniteDense
        try {
            repeat(2) {
                assertTrue(delivery.fetch(pack))
                assertEquals(PlayPackPhase.Pending, delivery.states.value[pack]?.phase)
                delivery.cancel(pack)
                queue.drain()
                assertEquals(PlayPackPhase.Canceled, delivery.states.value[pack]?.phase)
                assertTrue(directory.listFiles().orEmpty().isEmpty())
            }
        } finally {
            delivery.close()
            queue.drain()
        }
    }
}
