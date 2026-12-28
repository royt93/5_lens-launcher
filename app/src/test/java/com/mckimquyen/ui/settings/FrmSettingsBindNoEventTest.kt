package com.mckimquyen.ui.settings

import android.app.Application
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Observer
import com.mckimquyen.R
import com.mckimquyen.services.AppEventManager
import com.mckimquyen.ui.FrmSettings
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FrmSettingsBindNoEventTest {
    @get:Rule val executor = InstantTaskExecutorRule()

    @Test
    fun showingTheTabWithSavedSwitchesBroadcastsNoEdit() {
        val settings = UtilSettings(RuntimeEnvironment.getApplication())
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, true)
        settings.save(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES, true)
        settings.saveSmartFocusBias(com.mckimquyen.model.LensWorkspace.DEFAULT_LENS_ID, true)
        var edits = 0
        val observer = Observer<Any?> { edits++ }
        AppEventManager.appsEdited.observeForever(observer)
        AppEventManager.notificationBadgeSettingChanged.observeForever(observer)
        try {
            val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
            activity.setTheme(R.style.AppTheme_NoActionBar)
            val baseline = edits
            val fragment = FrmSettings()
            activity.supportFragmentManager.beginTransaction().add(android.R.id.content, fragment).commitNow()
            assertTrue("positive control: the tab inflated", fragment.view != null)
            assertEquals("binding saved values must not look like a user edit", baseline, edits)
        } finally {
            AppEventManager.appsEdited.removeObserver(observer)
            AppEventManager.notificationBadgeSettingChanged.removeObserver(observer)
        }
    }

    @Test
    fun aRealToggleStillBroadcastsAnEdit() {
        val settings = UtilSettings(RuntimeEnvironment.getApplication())
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, false)
        var edits = 0
        val observer = Observer<Any?> { edits++ }
        AppEventManager.appsEdited.observeForever(observer)
        try {
            val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
            activity.setTheme(R.style.AppTheme_NoActionBar)
            val fragment = FrmSettings()
            activity.supportFragmentManager.beginTransaction().add(android.R.id.content, fragment).commitNow()
            val baseline = edits
            fragment.requireView().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swCleanLensMode).isChecked = true
            assertTrue("a user toggle must still reach ActHome", edits > baseline)
        } finally {
            AppEventManager.appsEdited.removeObserver(observer)
        }
    }
}
