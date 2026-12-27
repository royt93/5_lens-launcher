package com.mckimquyen.ui.settings

import android.content.ActivityNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SafeLaunchTest {
    @Test
    fun aPickerThatCannotBeResolvedReportsUnavailableInsteadOfThrowing() {
        var unavailable = 0
        SettingsIntentHelper.launchPickerSafely({ throw ActivityNotFoundException("no document picker") }, { unavailable++ })
        assertEquals(1, unavailable)
    }

    @Test
    fun aPickerThatLaunchesDoesNotReportUnavailable() {
        var launched = false
        var unavailable = false
        SettingsIntentHelper.launchPickerSafely({ launched = true }, { unavailable = true })
        assertTrue("positive control: the launch ran", launched)
        assertFalse(unavailable)
    }

    @Test
    fun aFailingDatabaseBlockIsReportedNotRethrown() = runBlocking {
        var reported: Exception? = null
        runGuarded({ reported = it }) { throw IllegalStateException("disk full") }
        assertEquals("disk full", reported?.message)
    }

    @Test
    fun aBlockThatSucceedsReportsNothing() = runBlocking {
        var ran = false
        var reported: Exception? = null
        runGuarded({ reported = it }) { ran = true }
        assertTrue(ran)
        assertEquals(null, reported)
    }

    @Test
    fun cancellationStillPropagates() = runBlocking {
        try {
            runGuarded({ fail("cancellation must not be reported as a failure") }) { throw CancellationException("left screen") }
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
        }
    }
}
