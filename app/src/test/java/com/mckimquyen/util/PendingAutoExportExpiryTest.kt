package com.mckimquyen.util

import androidx.preference.PreferenceManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The "share the lens image" request is stored so that it survives the process being killed, but with no age limit a request left behind by a killed run
 * opened the share sheet on some later cold start without any tap.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PendingAutoExportExpiryTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val settings get() = UtilSettings(context)

    private fun backdate(ageMs: Long) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putLong(UtilSettings.KEY_PENDING_AUTO_EXPORT_LENS_AT, System.currentTimeMillis() - ageMs).commit()
    }

    @Test
    fun aRequestJustMadeIsPending() {
        settings.setPendingAutoExportLens(true)
        assertTrue(settings.hasPendingAutoExportLens())
    }

    @Test
    fun aRequestInsideTheWindowIsStillPending() {
        settings.setPendingAutoExportLens(true)
        backdate(UtilSettings.PENDING_AUTO_EXPORT_MAX_AGE_MS - 1_000L)
        assertTrue("a kill and restart within the window must still resume the export", settings.hasPendingAutoExportLens())
    }

    @Test
    fun aRequestPastTheWindowIsDroppedAndCleared() {
        settings.setPendingAutoExportLens(true)
        backdate(UtilSettings.PENDING_AUTO_EXPORT_MAX_AGE_MS + 1_000L)
        assertFalse("an old request must not open the share sheet", settings.hasPendingAutoExportLens())
        assertFalse("and it is removed, not just ignored", PreferenceManager.getDefaultSharedPreferences(context).contains(UtilSettings.KEY_PENDING_AUTO_EXPORT_LENS))
    }

    @Test
    fun aFlagWithoutATimestampFromAnOlderBuildIsDropped() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(UtilSettings.KEY_PENDING_AUTO_EXPORT_LENS, true).commit()
        assertFalse("no age means no way to know it is fresh", settings.hasPendingAutoExportLens())
    }

    @Test
    fun clearingRemovesTheTimestampToo() {
        settings.setPendingAutoExportLens(true)
        settings.clearPendingAutoExportLens()
        assertFalse(settings.hasPendingAutoExportLens())
        assertFalse(PreferenceManager.getDefaultSharedPreferences(context).contains(UtilSettings.KEY_PENDING_AUTO_EXPORT_LENS_AT))
    }

    @Test
    fun settingItToFalseClearsItToo() {
        settings.setPendingAutoExportLens(true)
        settings.setPendingAutoExportLens(false)
        assertFalse(settings.hasPendingAutoExportLens())
        assertFalse(PreferenceManager.getDefaultSharedPreferences(context).contains(UtilSettings.KEY_PENDING_AUTO_EXPORT_LENS_AT))
    }
}
