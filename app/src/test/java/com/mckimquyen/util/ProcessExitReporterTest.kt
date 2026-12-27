package com.mckimquyen.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProcessExitReporterTest {
    private companion object {
        const val T1 = 1_000L
        const val T2 = 2_000L
        const val T3 = 3_000L
        const val IMPORTANCE_CACHED = 400
        const val RSS_KB = 2_097_152L
        const val REASON_ANR = 6
        const val REASON_LOW_MEMORY = 3
    }

    private val prefs by lazy {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(ProcessExitReporter.PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Before
    fun clean() = prefs.edit().clear().commit().let { }

    private fun exit(at: Long, reason: Int, description: String? = null) =
        ProcessExitReporter.Exit(at, reason, description, IMPORTANCE_CACHED, RSS_KB)

    @Test
    fun theTwoWaysAndroid17ReportsAMemoryLimiterKillAreRecognised() {
        assertTrue(ProcessExitReporter.isMemoryLimiterKill(ProcessExitReporter.REASON_MEMORY_LIMITER, null))
        assertTrue(ProcessExitReporter.isMemoryLimiterKill(ProcessExitReporter.REASON_OTHER, "killed by MemoryLimiter: rss over limit"))
    }

    @Test
    fun otherExitsAreNotMistakenForOne() {
        assertFalse(ProcessExitReporter.isMemoryLimiterKill(ProcessExitReporter.REASON_OTHER, "swiped away"))
        assertFalse(ProcessExitReporter.isMemoryLimiterKill(ProcessExitReporter.REASON_OTHER, null))
        assertFalse(ProcessExitReporter.isMemoryLimiterKill(REASON_LOW_MEMORY, "MemoryLimiter"))
        assertFalse(ProcessExitReporter.isMemoryLimiterKill(REASON_ANR, null))
    }

    @Test
    fun onlyExitsNewerThanTheLastSeenMarkCount() {
        val records = listOf(exit(T1, ProcessExitReporter.REASON_MEMORY_LIMITER), exit(T2, ProcessExitReporter.REASON_MEMORY_LIMITER), exit(T3, REASON_ANR))
        assertEquals(listOf(T2), ProcessExitReporter.newMemoryLimiterExits(records, T1).map { it.timestampMs })
        assertEquals(listOf(T1, T2), ProcessExitReporter.newMemoryLimiterExits(records, 0L).map { it.timestampMs })
        assertTrue(ProcessExitReporter.newMemoryLimiterExits(records, T3).isEmpty())
    }

    @Test
    fun anExitIsReportedOnceAcrossTwoStarts() {
        val records = listOf(exit(T1, ProcessExitReporter.REASON_OTHER, "MemoryLimiter"), exit(T2, REASON_ANR))
        assertEquals("first start reports it", 1, ProcessExitReporter.process(prefs, records).size)
        assertEquals("second start sees nothing new", 0, ProcessExitReporter.process(prefs, records).size)
    }

    @Test
    fun theMarkAdvancesPastOrdinaryExitsToo() {
        ProcessExitReporter.process(prefs, listOf(exit(T3, REASON_ANR)))
        val later = listOf(exit(T3, ProcessExitReporter.REASON_MEMORY_LIMITER))
        assertTrue("an exit at the marked time is not new", ProcessExitReporter.process(prefs, later).isEmpty())
    }

    @Test
    fun anEmptyHistoryChangesNothing() {
        assertTrue(ProcessExitReporter.process(prefs, emptyList()).isEmpty())
        assertFalse(prefs.contains("last_seen_ms"))
    }

    @Test
    fun aNewKillAfterAnEarlierOneIsStillReported() {
        ProcessExitReporter.process(prefs, listOf(exit(T1, ProcessExitReporter.REASON_MEMORY_LIMITER)))
        val hits = ProcessExitReporter.process(prefs, listOf(exit(T1, ProcessExitReporter.REASON_MEMORY_LIMITER), exit(T2, ProcessExitReporter.REASON_MEMORY_LIMITER)))
        assertEquals(listOf(T2), hits.map { it.timestampMs })
    }

    @Test
    fun aWrongTypedLastSeenValueIsTreatedAsMissing() {
        prefs.edit().putString("last_seen_ms", "not a number").commit()
        assertEquals(listOf(T1), ProcessExitReporter.process(prefs, listOf(exit(T1, ProcessExitReporter.REASON_MEMORY_LIMITER))).map { it.timestampMs })
    }
}
