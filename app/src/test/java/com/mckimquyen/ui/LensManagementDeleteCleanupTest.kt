package com.mckimquyen.ui

import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensManagementDeleteCleanupTest {
    private companion object {
        const val DELETED = "lens-gone"
        const val BIAS = 0.4f
    }

    private val settings get() = UtilSettings(RuntimeEnvironment.getApplication())

    private fun prepare() {
        settings.save(UtilSettings.KEY_ACTIVE_LENS_ID, DELETED)
        settings.save("${UtilSettings.KEY_SMART_FOCUS_BIAS}_$DELETED", BIAS)
    }

    private fun hasBias() = androidx.preference.PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication())
        .contains("${UtilSettings.KEY_SMART_FOCUS_BIAS}_$DELETED")

    private val survivors = listOf(LensWorkspace.createDefault())

    @Test
    fun `a delete that finishes after the screen was destroyed still cleans up and moves the active lens`() {
        prepare()
        assertTrue("positive control: the value is stored", hasBias())
        val controller = Robolectric.buildActivity(LensManagementActivity::class.java).setup()
        val activity = controller.get()
        assertEquals("positive control: the screen read the active lens", DELETED, settings.getString(UtilSettings.KEY_ACTIVE_LENS_ID))
        controller.destroy()
        assertTrue(activity.isDestroyed)

        activity.onLensDeleted(DELETED, survivors)

        assertEquals(LensWorkspace.DEFAULT_LENS_ID, settings.getString(UtilSettings.KEY_ACTIVE_LENS_ID))
        assertFalse("the deleted lens must not leave its Smart Focus value behind", hasBias())
    }

    @Test
    fun `a delete that finishes on a live screen cleans up the same way`() {
        prepare()
        val activity = Robolectric.buildActivity(LensManagementActivity::class.java).setup().get()

        activity.onLensDeleted(DELETED, survivors)

        assertEquals(LensWorkspace.DEFAULT_LENS_ID, settings.getString(UtilSettings.KEY_ACTIVE_LENS_ID))
        assertFalse(hasBias())
    }
}
