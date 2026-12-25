package com.mckimquyen.util

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.color.MaterialColors
import com.mckimquyen.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The theme fixes light navigation icons for every mode; Settings and VIP draw colorPrimary under the bar, so the override must follow that colour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UIUtilsNavigationBarContrastTest {
    private fun contrastAfterApplying(): Double {
        ApplicationProvider.getApplicationContext<Application>()
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        bars.isAppearanceLightNavigationBars = true
        UIUtils.applyPrimaryBarContrast(activity.window, View(activity), null)
        val underBar = MaterialColors.getColor(activity, androidx.appcompat.R.attr.colorPrimary, Color.MAGENTA)
        return ColorUtils.calculateContrast(if (bars.isAppearanceLightNavigationBars) Color.BLACK else Color.WHITE, underBar)
    }

    @Test
    @Config(qualifiers = "night")
    fun `navigation icons stay visible on the night primary strip`() {
        val ratio = contrastAfterApplying()
        assertTrue("night navigation icon contrast=$ratio", ratio >= MIN_ICON_CONTRAST)
    }

    @Test
    @Config(qualifiers = "notnight")
    fun `navigation icons stay visible on the day primary strip`() {
        val ratio = contrastAfterApplying()
        assertTrue("day navigation icon contrast=$ratio", ratio >= MIN_ICON_CONTRAST)
    }

    private companion object {
        const val MIN_ICON_CONTRAST = 3.0
    }
}
