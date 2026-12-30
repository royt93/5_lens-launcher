package com.mckimquyen.util

import androidx.appcompat.app.AppCompatDelegate
import org.junit.Assert.assertEquals
import org.junit.Test

class UtilNightModeUtilTest {
    private val modes = listOf(
        AppCompatDelegate.MODE_NIGHT_NO,
        AppCompatDelegate.MODE_NIGHT_YES,
        AppCompatDelegate.MODE_NIGHT_AUTO_TIME,
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    )

    @Test
    fun `every mode has its own row and comes back from it`() {
        assertEquals(listOf(0, 1, 2, 3), modes.map(UtilNightModeUtil::rowOf))
        assertEquals(modes, modes.map { UtilNightModeUtil.modeAt(UtilNightModeUtil.rowOf(it)) })
    }

    @Test
    fun `a mode or row that is not offered means Follow System`() {
        assertEquals(3, UtilNightModeUtil.rowOf(AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY))
        assertEquals(3, UtilNightModeUtil.rowOf(AppCompatDelegate.MODE_NIGHT_UNSPECIFIED))
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, UtilNightModeUtil.modeAt(-1))
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, UtilNightModeUtil.modeAt(4))
    }
}
