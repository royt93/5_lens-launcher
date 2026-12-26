package com.mckimquyen.ui

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import com.mckimquyen.R
import com.mckimquyen.feature.vip.ActVipManagement
import com.mckimquyen.testing.DeviceStateGuard
import com.mckimquyen.util.UtilSettings
import com.mckimquyen.views.SuperWebViewActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemChromeContrastWidgetTest {
    @get:Rule val deviceStateGuard = DeviceStateGuard()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(instrumentation.targetContext)
    private var originalDefaultNightMode = AppCompatDelegate.MODE_NIGHT_UNSPECIFIED

    @Before fun prepare() {
        assertTrue("ads must not start under instrumentation", !com.mckimquyen.util.AdSdkInitializer.isStarted())
        originalDefaultNightMode = AppCompatDelegate.getDefaultNightMode()
        check(prefs.edit().putBoolean(UtilSettings.KEY_READ_POLICY, true)
            .putBoolean(LANGUAGE_SELECTED_KEY, true).commit())
    }

    @After fun restoreNightMode() {
        instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(originalDefaultNightMode) }
    }

    @Test fun settingsOverflowContrastsWithThePaintedToolbarInBothModes() {
        val failures = mutableListOf<String>()
        NIGHT_MODES.forEach { mode ->
            instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode) }
            check(prefs.edit().putInt(UtilSettings.KEY_NIGHT_MODE, mode).commit())
            ActivityScenario.launch(ActSettings::class.java).use { scenario ->
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    assertNightMode(activity, mode)
                    val toolbar = activity.findViewById<MaterialToolbar>(R.id.toolbar)
                    assertTrue("menu must be inflated", toolbar.menu.size() > 0)
                    val backgroundBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                    val background = try {
                        toolbar.background.draw(Canvas(backgroundBitmap))
                        backgroundBitmap.getPixel(0, 0)
                    } finally { backgroundBitmap.recycle() }
                    val icon = requireNotNull(toolbar.overflowIcon) { "overflow icon must exist" }
                    val bitmap = Bitmap.createBitmap(icon.intrinsicWidth, icon.intrinsicHeight, Bitmap.Config.ARGB_8888)
                    val oldBounds = android.graphics.Rect(icon.bounds)
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    try {
                        icon.setBounds(0, 0, bitmap.width, bitmap.height)
                        icon.draw(Canvas(bitmap))
                        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    } finally {
                        icon.bounds = oldBounds
                        bitmap.recycle()
                    }
                    val foreground = pixels.maxBy { Color.alpha(it) }
                    assertTrue("positive control: drawable paints pixels", Color.alpha(foreground) > 0)
                    val ratio = ColorUtils.calculateContrast(ColorUtils.compositeColors(foreground, background), background)
                    Log.i(TAG, "overflow mode=$mode bg=${Integer.toHexString(background)} fg=${Integer.toHexString(foreground)} ratio=$ratio")
                    if (ratio < MIN_ICON_CONTRAST) failures.add("overflow mode=$mode contrast=$ratio")
                    val expected = MaterialColors.getColor(toolbar, com.google.android.material.R.attr.colorOnPrimary)
                    if (expected != foreground) failures.add("overflow mode=$mode must use resolved onPrimary")
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun navigationIconsContrastWithTheActualBottomInsetBackground() {
        val failures = mutableListOf<String>()
        NIGHT_MODES.forEach { mode ->
            check(prefs.edit().putInt(UtilSettings.KEY_NIGHT_MODE, mode).commit())
            instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode) }
            listOf(ActSettings::class.java, ActVipManagement::class.java, ActAbout::class.java,
                SuperWebViewActivity::class.java, LensManagementActivity::class.java, LensSettingsActivity::class.java).forEach { screen ->
                val intent = Intent(instrumentation.targetContext, screen)
                    .putExtra(SuperWebViewActivity.KEY_URL, AUDIT_WEB_URL)
                    .putExtra(LensSettingsActivity.EXTRA_LENS_ID, "default")
                ActivityScenario.launch<Activity>(intent).use { scenario ->
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        val rootId = when (activity) {
                            is LensManagementActivity -> R.id.lensManagementRoot
                            is LensSettingsActivity -> R.id.lensSettingsRoot
                            else -> R.id.rootLayout
                        }
                        val root = activity.findViewById<View>(rootId)
                        if (InstrumentationRegistry.getArguments().getString(CAPTURE_ARG) == "true") {
                            val directory = java.io.File(activity.filesDir, SHOT_DIR).apply { mkdirs() }
                            val orientation = activity.resources.configuration.orientation
                            val font = activity.resources.configuration.fontScale
                            val file = java.io.File(directory, "${screen.simpleName}-mode$mode-orientation$orientation-font$font.png")
                            val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                            try { file.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) } }
                            finally { screenshot.recycle() }
                        }
                        assertTrue("root must be laid out", root.width > 0 && root.height > 0)
                        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                        val background = try {
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface))
                            root.draw(canvas)
                            bitmap.getPixel(bitmap.width / 2, bitmap.height - 1)
                        } finally { bitmap.recycle() }
                            // The page inside a WebView is drawn by the page itself (the test URL is an error page whose colour changes), so the app's
                            // own surface is the only background this screen controls.
                            .let { drawn ->
                                if (activity is SuperWebViewActivity) {
                                    MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface)
                                } else {
                                    drawn
                                }
                            }
                        // Before API 35 the controller only reports an appearance the app set itself, not the one the theme implies (it returns 0),
                        // so the theme's windowLightNavigationBar has to be read from the decor's system UI flags as well.
                        @Suppress("DEPRECATION")
                        val darkIcons = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                            .isAppearanceLightNavigationBars ||
                            (activity.window.decorView.windowSystemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0
                        val foreground = if (darkIcons) Color.BLACK else Color.WHITE
                        val ratio = ColorUtils.calculateContrast(foreground, background)
                        val message = "${screen.simpleName} mode=$mode bottom=${Integer.toHexString(background)} darkIcons=$darkIcons ratio=$ratio"
                        Log.i(TAG, message)
                        if (ratio < MIN_ICON_CONTRAST) failures.add(message)
                    }
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** MED-04: the two screens that paint colorPrimary under the status bar must pick the icon colour that contrasts more with it. */
    @Test fun statusIconsContrastWithTheActualTopInsetBackground() {
        val failures = mutableListOf<String>()
        NIGHT_MODES.forEach { mode ->
            check(prefs.edit().putInt(UtilSettings.KEY_NIGHT_MODE, mode).commit())
            instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode) }
            listOf(ActSettings::class.java, ActVipManagement::class.java).forEach { screen ->
                ActivityScenario.launch<Activity>(Intent(instrumentation.targetContext, screen)).use { scenario ->
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        val root = activity.findViewById<View>(R.id.rootLayout)
                        assertTrue("root must be laid out", root.width > 0 && root.height > 0)
                        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                        val background = try {
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface))
                            root.draw(canvas)
                            bitmap.getPixel(bitmap.width / 2, 0)
                        } finally { bitmap.recycle() }
                        val darkIcons = WindowCompat.getInsetsController(activity.window, activity.window.decorView).isAppearanceLightStatusBars
                        val ratio = ColorUtils.calculateContrast(if (darkIcons) Color.BLACK else Color.WHITE, background)
                        val message = "${screen.simpleName} mode=$mode top=${Integer.toHexString(background)} darkIcons=$darkIcons ratio=$ratio"
                        Log.i(TAG, message)
                        if (ratio < MIN_ICON_CONTRAST) failures.add(message)
                    }
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun assertNightMode(activity: Activity, mode: Int) {
        val expected = if (mode == AppCompatDelegate.MODE_NIGHT_YES) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        assertEquals(expected, activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
    }

    private companion object {
        const val TAG = "ChromeContrast"
        const val CAPTURE_ARG = "captureChromeAudit"
        const val SHOT_DIR = "chrome-audit"
        const val PNG_QUALITY = 100
        const val AUDIT_WEB_URL = "https://loitp.notion.site/"
        const val MIN_ICON_CONTRAST = 3.0
        const val LANGUAGE_SELECTED_KEY = "Locale.Helper.Language.Selected"
        val NIGHT_MODES = listOf(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)
    }
}
