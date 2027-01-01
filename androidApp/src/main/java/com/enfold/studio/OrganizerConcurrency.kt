package com.enfold.studio

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal fun organizerPipelineWidth(lowMemory: Boolean, totalRam: Long, freeRam: Long, cores: Int): Int =
    if (!lowMemory && totalRam >= (5L shl 30) && freeRam >= (2L shl 30) && cores >= 4) 2 else 1

/** A single durable scan owns these workers until they finish. Wake-ups cannot duplicate it. */
internal suspend fun <T> forEachOrganizerJob(jobs: List<T>, width: Int, work: suspend (T) -> Unit) = coroutineScope {
    val next = AtomicInteger()
    repeat(width.coerceIn(1, 2).coerceAtMost(jobs.size)) {
        launch {
            while (true) {
                val index = next.getAndIncrement()
                if (index >= jobs.size) break
                work(jobs[index])
            }
        }
    }
}
