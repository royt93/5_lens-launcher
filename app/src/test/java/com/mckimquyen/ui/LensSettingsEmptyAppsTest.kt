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
        assertEquals(RuntimeEnvironment.getApplication().getString(R.string.error_too_many_apps), messageFor(emptyList()))
    }

    @Test
    fun `choosing apps with every app hidden says so`() {
        val hidden = com.mckimquyen.model.App(label = "Mail", packageName = "com.test.mail", name = "Main", isVisible = false)
        assertEquals("Every app is hidden. Show one in the Apps tab first.", messageFor(listOf(hidden)))
    }

    private fun messageFor(apps: List<com.mckimquyen.model.App>): String? {
        AppDatabase.init(RuntimeEnvironment.getApplication())
        runBlocking {
            AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace("empty-lens", "Work"))
            apps.forEach {
                AppDatabase.getInstance().appPersistentDao().insert(
                    com.mckimquyen.model.AppPersistent.defaults(it.packageName.toString(), "Main", "empty-lens").copy(appVisible = false)
                )
            }
        }
        RAppsSingleton.instance.apps = ArrayList(apps)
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

        val message = requireNotNull(controller.get().dialogForTest).findViewById<TextView>(android.R.id.message)?.text?.toString()
        controller.pause().stop().destroy()
        RAppsSingleton.instance.clearAllData()
        return message
    }
}
