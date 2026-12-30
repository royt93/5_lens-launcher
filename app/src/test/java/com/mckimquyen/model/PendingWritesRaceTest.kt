package com.mckimquyen.model

import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class PendingWritesRaceTest {

    @Test
    fun `a write that finishes while another reader starts waiting does not break that reader`() {
        @Suppress("UNCHECKED_CAST")
        val pending = AppPersistent::class.java.getDeclaredField("pendingWrites").apply { isAccessible = true }.get(null) as MutableSet<Job>
        val finished = Job().apply { complete() }
        val running = AtomicBoolean(true)
        val writer = thread { while (running.get()) { pending.add(finished); pending.remove(finished) } }
        try {
            runBlocking { repeat(READS) { AppPersistent.awaitPendingWrites() } }
        } finally {
            running.set(false)
            writer.join()
            pending.remove(finished)
        }
    }

    private companion object {
        const val READS = 300_000
    }
}
