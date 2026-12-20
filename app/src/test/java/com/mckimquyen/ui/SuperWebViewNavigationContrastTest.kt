package com.mckimquyen.ui

import android.app.Application
import android.content.Intent
import android.graphics.Color
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.color.MaterialColors
import com.mckimquyen.R
import com.mckimquyen.util.UtilSettings
import com.mckimquyen.views.SuperWebViewActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "night")
class SuperWebViewNavigationContrastTest {
    @Test fun navigationIconsRemainVisibleOnTheNightSurface() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        check(PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(UtilSettings.KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_YES).commit())
        // An empty URL exercises system-bar setup without Robolectric's unsupported WebView features.
        val intent = Intent(context, SuperWebViewActivity::class.java)
        Robolectric.buildActivity(SuperWebViewActivity::class.java, intent).use { controller ->
            val activity = controller.get()
            activity.setTheme(R.style.AppTheme_NoActionBar)
            val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            bars.isAppearanceLightNavigationBars = true
            controller.setup()
            val surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.MAGENTA)
            val ratio = ColorUtils.calculateContrast(if (bars.isAppearanceLightNavigationBars) Color.BLACK else Color.WHITE, surface)
            assertTrue("navigation icons contrast=$ratio", ratio >= MIN_ICON_CONTRAST)
        }
    }

    private companion object {
        const val MIN_ICON_CONTRAST = 3.0
    }
}
