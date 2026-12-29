package com.mckimquyen.ui

import android.content.Intent
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LensLockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensManagementLockedSettingsTest {
    private companion object {
        const val SECOND_LENS = "private-lens"
    }

    private val locks get() = LensLockStore(RuntimeEnvironment.getApplication())

    private fun openedActivity(intent: Intent?): String? = intent?.component?.className

    private fun settingsTarget(locked: Boolean): Intent? {
        locks.saveLocked(SECOND_LENS, locked)
        val activity = Robolectric.buildActivity(LensManagementActivity::class.java).setup().get()
        while (shadowOf(activity).nextStartedActivity != null) { /* drop anything started while the screen came up */ }
        activity.openLensSettingsForTest(LensWorkspace(id = SECOND_LENS, name = "Private"))
        return shadowOf(activity).nextStartedActivity
    }

    @Test
    fun `an unlocked lens opens its settings`() {
        val intent = settingsTarget(locked = false)
        assertNotNull("positive control: the settings screen is started", intent)
        assertEquals(LensSettingsActivity::class.java.name, openedActivity(intent))
        assertEquals(SECOND_LENS, intent?.getStringExtra(LensSettingsActivity.EXTRA_LENS_ID))
    }

    @Test
    fun `a locked lens does not open its settings`() {
        assertNull(settingsTarget(locked = true))
    }
}
