package com.mckimquyen.util

import android.graphics.Color
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class ReadableOnColorTest {
    private fun contrast(fg: Int, bg: Int) = ColorUtils.calculateContrast(fg, ColorUtils.setAlphaComponent(bg, 0xFF))

    @Test
    fun `the S24U pair is below 4_5 and the helper repairs it`() {
        val primary = Color.parseColor("#387AFF")
        // Positive control: Material You's own on-colour there is a tinted white. #FFFBFF reproduces the 3.80:1 the device test printed
        // (3.798 here vs 3.8005 there; the exact tint is not recorded), and even a pure white is under 4.5.
        val deviceOnPrimary = Color.parseColor("#FFFBFF")
        assertEquals(3.80, contrast(deviceOnPrimary, primary), 0.01)
        assertTrue(contrast(Color.WHITE, primary) < ReadableOnColor.MIN_TEXT_CONTRAST)

        val chosen = ReadableOnColor.over(primary, deviceOnPrimary)

        assertTrue("chosen colour must reach 4.5:1, was ${contrast(chosen, primary)}", contrast(chosen, primary) >= ReadableOnColor.MIN_TEXT_CONTRAST)
        assertEquals(Color.BLACK, chosen)
    }

    @Test
    fun `a preferred colour that already reads well is kept`() {
        val darkRed = Color.parseColor("#B51939") // the app's own light primary
        assertTrue(contrast(Color.WHITE, darkRed) >= ReadableOnColor.MIN_TEXT_CONTRAST)

        assertEquals(Color.WHITE, ReadableOnColor.over(darkRed, Color.WHITE))
    }

    @Test
    fun `a light primary gets dark text and a dark primary gets light text`() {
        assertEquals(Color.BLACK, ReadableOnColor.over(Color.parseColor("#FFB3B8"), Color.WHITE))
        assertEquals(Color.WHITE, ReadableOnColor.over(Color.parseColor("#1A237E"), Color.BLACK))
    }

    @Test
    fun `every result over a sweep of backgrounds reaches the best contrast available`() {
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val bg = Color.rgb(r, g, b)
            val chosen = ReadableOnColor.over(bg, Color.WHITE)
            val best = maxOf(contrast(Color.WHITE, bg), contrast(Color.BLACK, bg))
            assertTrue("bg=#%06X chosen=%.2f best=%.2f".format(bg and 0xFFFFFF, contrast(chosen, bg), best), contrast(chosen, bg) >= minOf(best, ReadableOnColor.MIN_TEXT_CONTRAST) - 1e-9)
        }
    }

    @Test
    fun `translucent backgrounds are treated as opaque`() {
        val translucent = ColorUtils.setAlphaComponent(Color.parseColor("#387AFF"), 0x40)
        assertEquals(Color.BLACK, ReadableOnColor.over(translucent, Color.WHITE))
    }
}
