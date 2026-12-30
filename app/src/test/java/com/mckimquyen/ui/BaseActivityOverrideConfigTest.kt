package com.mckimquyen.ui

import android.content.res.Configuration
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h720dp-port")
class BaseActivityOverrideConfigTest {

    // ActHome and ActSettings declare android:configChanges: their resources are updated in place, without a recreate.
    @Test
    fun `a screen that handles rotation itself still sees the new orientation and width`() {
        val controller = Robolectric.buildActivity(BaseActivity::class.java)
        controller.get().setTheme(R.style.AppTheme_NoActionBar)
        val activity = controller.create().get()

        rotateForTest("+w720dp-h360dp-land")

        assertEquals(Configuration.ORIENTATION_LANDSCAPE, activity.resources.configuration.orientation)
        assertEquals(720, activity.resources.configuration.screenWidthDp)
    }

    @Test
    fun `the picked language, its direction and the clamped font scale stay after rotation`() {
        PreferenceManager.getDefaultSharedPreferences(ApplicationProvider.getApplicationContext())
            .edit().putString("Locale.Helper.Selected.Language", "ar").commit()
        RuntimeEnvironment.setFontScale(3f)
        val controller = Robolectric.buildActivity(BaseActivity::class.java)
        controller.get().setTheme(R.style.AppTheme_NoActionBar)
        val activity = controller.create().get()

        rotateForTest("+w720dp-h360dp-land")

        assertEquals(android.view.View.LAYOUT_DIRECTION_RTL, activity.resources.configuration.layoutDirection)
        assertEquals("ar", activity.resources.configuration.locales[0].language)
        assertEquals(BaseActivity.MAX_SUPPORTED_FONT_SCALE, activity.resources.configuration.fontScale)
    }
}
