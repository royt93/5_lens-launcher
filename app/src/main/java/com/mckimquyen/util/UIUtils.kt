package com.mckimquyen.util

import android.graphics.Color
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import android.view.Window
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

object UIUtils {

    /**
     * Status-bar icons for a bar painted in colorPrimary: a light primary (dark mode) needs dark icons,
     * a dark primary needs light ones. Navigation-bar icons follow colorPrimary too: both callers paint it under the bar. Also tints the toolbar title and
     * navigation icon with colorOnPrimary.
     */
    fun applyPrimaryBarContrast(window: Window, anchor: View, toolbar: com.google.android.material.appbar.MaterialToolbar?) {
        val primary = MaterialColors.getColor(anchor, androidx.appcompat.R.attr.colorPrimary)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = prefersDarkIcons(primary)
        // The theme fixes light navigation icons for every mode; the strip under the bar shows the root's colorPrimary.
        bars.isAppearanceLightNavigationBars = prefersDarkIcons(primary)
        val onPrimary = MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorOnPrimary)
        toolbar?.setTitleTextColor(onPrimary)
        toolbar?.setNavigationIconTint(onPrimary)
    }

    /** Black and white icons contrast equally near luminance 0.18, so a cut at 0.5 leaves mid-light bars with white icons. */
    fun prefersDarkIcons(background: Int): Boolean =
        ColorUtils.calculateContrast(Color.BLACK, background) >= ColorUtils.calculateContrast(Color.WHITE, background)

    fun setupEdgeToEdge1(window: Window) {
        // Edge-to-edge cho Android 10+ (API 29+)
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }

    @JvmOverloads
    fun setupEdgeToEdge2(
        rootView: View,
        paddingTop: Boolean = true,
        paddingBottom: Boolean = true,
        includeIme: Boolean = false,
    ) {
        // Nếu cần inset padding cho layout chính
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // With edge-to-edge the window does not resize for the keyboard, so a field near the bottom needs this.
            val bottomInset = if (includeIme) {
                maxOf(systemBars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            } else {
                systemBars.bottom
            }
            view.setPadding(
                /* left = */ systemBars.left,
                /* top = */ if (paddingTop) systemBars.top else 0,
                /* right = */ systemBars.right,
                /* bottom = */ if (paddingBottom) bottomInset else 0,
            )
            WindowInsetsCompat.CONSUMED
        }
    }
}
