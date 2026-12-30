package com.mckimquyen.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** ActBase reads the night mode in every Activity's onCreate, so a damaged stored value must fall back instead of crashing each launch. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class UtilSettingsNightModeTest {

    private fun freshSettings(): UtilSettings {
        val context = RuntimeEnvironment.getApplication()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        return UtilSettings(context)
    }

    private fun rawPrefs() =
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())

    @Test
    fun `stored modes round trip`() {
        val settings = freshSettings()
        listOf(
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES,
            AppCompatDelegate.MODE_NIGHT_AUTO_TIME,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        ).forEach { mode ->
            rawPrefs().edit().putInt(UtilSettings.KEY_NIGHT_MODE, mode).commit()
            assertEquals(mode, settings.nightMode)
        }
    }

    @Test
    fun `an unknown stored mode follows the system`() {
        val settings = freshSettings()
        rawPrefs().edit().putInt(UtilSettings.KEY_NIGHT_MODE, 99).commit()
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, settings.nightMode)
    }

    @Test
    fun `a wrong typed stored value reads the same default as a missing key`() {
        val settings = freshSettings()
        val missingKeyMode = settings.nightMode
        rawPrefs().edit().putString(UtilSettings.KEY_NIGHT_MODE, "not-an-int").commit()
        assertEquals(missingKeyMode, settings.nightMode)
        assertEquals(UtilSettings.DEFAULT_NIGHT_MODE, settings.nightMode)
    }
}
