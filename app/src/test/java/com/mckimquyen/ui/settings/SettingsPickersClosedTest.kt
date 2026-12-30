package com.mckimquyen.ui.settings

import android.app.Activity
import android.app.Application
import android.view.View
import androidx.fragment.app.FragmentActivity
import com.mckimquyen.R
import com.mckimquyen.ui.FrmSettings
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsPickersClosedTest {

    @Test
    fun `the background colour picker closes with the other settings dialogs`() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val coordinator = SettingsDialogCoordinator()
        coordinator.showBackgroundColorDialog(activity, UtilSettings(RuntimeEnvironment.getApplication())) {}
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue("positive control: the picker is open", dialog.isShowing)

        coordinator.dismissAllDialogs()

        assertFalse(dialog.isShowing)
        controller.pause().stop().destroy()
    }

    @Test
    fun `the launcher mode picker closes with its screen`() {
        val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val fragment = FrmSettings()
        activity.supportFragmentManager.beginTransaction().add(android.R.id.content, fragment).commitNow()
        fragment.requireView().findViewById<View>(R.id.llLauncherMode).performClick()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue("positive control: the picker is open", dialog.isShowing)

        activity.supportFragmentManager.beginTransaction().remove(fragment).commitNow()

        assertFalse(dialog.isShowing)
        controller.pause().stop().destroy()
    }
}
