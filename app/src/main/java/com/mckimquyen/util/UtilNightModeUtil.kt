package com.mckimquyen.util

import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatDelegate.NightMode
import com.mckimquyen.R

/** The night modes offered to the user, in the order of the rows of R.array.night_modes. */
object UtilNightModeUtil {

    private val MODES = intArrayOf(
        AppCompatDelegate.MODE_NIGHT_NO,
        AppCompatDelegate.MODE_NIGHT_YES,
        AppCompatDelegate.MODE_NIGHT_AUTO_TIME,
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    )

    /** A mode without a row of its own reads as Follow System. */
    @JvmStatic
    fun rowOf(@NightMode nightMode: Int): Int = MODES.indexOf(nightMode).takeIf { it >= 0 } ?: MODES.lastIndex

    @JvmStatic
    @NightMode
    fun modeAt(row: Int): Int = MODES.getOrElse(row) { AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM }

    @JvmStatic
    fun getNightModeDisplayName(resources: Resources, @NightMode nightMode: Int): String =
        resources.getStringArray(R.array.night_modes)[rowOf(nightMode)]
}
