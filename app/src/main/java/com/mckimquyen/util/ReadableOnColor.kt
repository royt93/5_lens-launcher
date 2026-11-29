package com.mckimquyen.util

import android.graphics.Color
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils

/**
 * UI-033: the colour for text or an icon drawn over an arbitrary background, such as the dynamic `colorPrimary` Material You resolves
 * per phone. The theme's own `colorOnPrimary` is paired by Android and is not guaranteed to reach 4.5:1 (S24U: white over #387AFF is 3.80:1).
 */
object ReadableOnColor {
    /** WCAG 1.4.3 for normal text. */
    const val MIN_TEXT_CONTRAST = 4.5

    /**
     * [preferred] (the theme's own on-colour, so a design that already reads well is left alone) when it reaches [MIN_TEXT_CONTRAST] over
     * [background]; otherwise whichever of white and black reads better. The background is treated as opaque.
     */
    @JvmStatic
    @ColorInt
    fun over(@ColorInt background: Int, @ColorInt preferred: Int): Int {
        val opaqueBackground = ColorUtils.setAlphaComponent(background, 0xFF)
        if (ColorUtils.calculateContrast(preferred, opaqueBackground) >= MIN_TEXT_CONTRAST) return preferred
        val white = ColorUtils.calculateContrast(Color.WHITE, opaqueBackground)
        val black = ColorUtils.calculateContrast(Color.BLACK, opaqueBackground)
        return if (white >= black) Color.WHITE else Color.BLACK
    }
}
