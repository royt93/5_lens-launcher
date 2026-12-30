package com.mckimquyen.ui

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LensSettingsEmptyAppsTest {

    @Test
    fun `choosing apps with no app loaded says the apps failed to load`() {
        AppDatabase.init(RuntimeEnvironment.getApplication())
        runBlocking { AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace("empty-lens", "Work")) }
        RAppsSingleton.instance.clearAllData()
        val controller = Robolectric.buildActivity(
            LensSettingsActivity::class.java, Intent().putExtra(LensSettingsActivity.EXTRA_LENS_ID, "empty-lens")
        ).setup()
        val button = controller.get().findViewById<View>(R.id.btLensSettingsApps)
        val deadline = System.currentTimeMillis() + 5_000
        while (!button.isEnabled && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("positive control: the screen loaded", button.isEnabled)

        button.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val message = requireNotNull(controller.get().dialogForTest).findViewById<TextView>(android.R.id.message)
        assertEquals(controller.get().getString(R.string.error_too_many_apps), message?.text.toString())
        controller.pause().stop().destroy()
    }
}
