package com.mckimquyen.ui

import android.app.Application
import android.graphics.Color
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.color.MaterialColors
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "night")
class ActAboutNavigationContrastTest {
    @Test fun navigationIconsRemainVisibleOnTheNightSurface() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        check(prefs.edit().putInt(UtilSettings.KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_YES).commit())
        Robolectric.buildActivity(ActAbout::class.java).use { controller ->
            val activity = controller.get()
            activity.setTheme(com.mckimquyen.R.style.AppTheme_NoActionBar)
            val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            bars.isAppearanceLightNavigationBars = true
            controller.setup()
            val darkIcons = bars.isAppearanceLightNavigationBars
            val surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.MAGENTA)
            val ratio = ColorUtils.calculateContrast(if (darkIcons) Color.BLACK else Color.WHITE, surface)
            assertTrue("navigation icons contrast=$ratio", ratio >= MIN_ICON_CONTRAST)
        }
    }

    private companion object {
        const val MIN_ICON_CONTRAST = 3.0
    }
}
