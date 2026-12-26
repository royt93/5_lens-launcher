package com.mckimquyen.util

import android.app.Application
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** MED-04: icons go dark or light by whichever contrasts more, not by a luminance cut at 0.5 (the real crossover is near 0.18). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UIUtilsIconContrastChoiceTest {
    private companion object {
        const val S24U_NIGHT_PRIMARY = 0xFF94B8FF.toInt()
        const val MIN_ICON_CONTRAST = 3.0
        const val GRAY_STEP = 5
    }

    private fun contrast(icon: Int, background: Int) = ColorUtils.calculateContrast(icon, background)

    @Test
    fun theMidLightBlueThatBrokeTheS24UGetsDarkIcons() {
        assertTrue(UIUtils.prefersDarkIcons(S24U_NIGHT_PRIMARY))
        assertTrue(contrast(Color.BLACK, S24U_NIGHT_PRIMARY) >= MIN_ICON_CONTRAST)
    }

    @Test
    fun extremesKeepTheirObviousChoice() {
        assertTrue(UIUtils.prefersDarkIcons(Color.WHITE))
        assertFalse(UIUtils.prefersDarkIcons(Color.BLACK))
        assertFalse(UIUtils.prefersDarkIcons(0xFF1B1B1F.toInt()))
    }

    @Test
    fun everyGrayGetsTheIconColourWithTheHigherContrast() {
        for (level in 0..255 step GRAY_STEP) {
            val gray = Color.rgb(level, level, level)
            val dark = UIUtils.prefersDarkIcons(gray)
            val chosen = contrast(if (dark) Color.BLACK else Color.WHITE, gray)
            val other = contrast(if (dark) Color.WHITE else Color.BLACK, gray)
            assertTrue("gray $level picked the weaker icon colour ($chosen vs $other)", chosen >= other)
        }
    }

    @Test
    fun noBackgroundEverLeavesTheChosenIconsBelowTheMinimum() {
        for (red in 0..255 step 51) for (green in 0..255 step 51) for (blue in 0..255 step 51) {
            val background = Color.rgb(red, green, blue)
            val dark = UIUtils.prefersDarkIcons(background)
            val ratio = contrast(if (dark) Color.BLACK else Color.WHITE, background)
            assertTrue("#${Integer.toHexString(background)} icons contrast only $ratio", ratio >= MIN_ICON_CONTRAST)
        }
    }

    @Test
    fun anExactTieIsDecidedTheSameWayEveryTime() {
        val first = UIUtils.prefersDarkIcons(Color.rgb(118, 118, 118))
        assertEquals(first, UIUtils.prefersDarkIcons(Color.rgb(118, 118, 118)))
    }
}
