package com.mckimquyen.feature.vip

import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class VipDateFormatTest {
    private companion object {
        const val CHRISTMAS_NOON_UTC_MS = 1_798_200_000_000L
    }

    private val previousZone = TimeZone.getDefault()

    @Before
    fun useUtc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun restoreZone() = TimeZone.setDefault(previousZone)

    @Test
    fun usReadersGetMonthFirst() {
        val text = formatVipDate(CHRISTMAS_NOON_UTC_MS, Locale.US)
        assertTrue("month first in en-US: $text", text.startsWith("12/25"))
    }

    @Test
    fun frenchReadersGetDayFirst() {
        val text = formatVipDate(CHRISTMAS_NOON_UTC_MS, Locale.FRANCE)
        assertTrue("day first in fr-FR: $text", text.startsWith("25/12"))
    }
}
