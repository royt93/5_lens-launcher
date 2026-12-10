package com.mckimquyen.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyOptionsPolicyTest {
    @Test
    fun shownOnlyWhenUmpSaysRequiredInAdMobMode() {
        assertTrue(PrivacyOptionsPolicy.isVisible("REQUIRED", isAdMobMode = true))
        assertTrue(PrivacyOptionsPolicy.isVisible("required", isAdMobMode = true))
    }

    @Test
    fun hiddenForEveryOtherStatus() {
        listOf("NOT_REQUIRED", "UNKNOWN", "UNAVAILABLE (chưa requestConsentInfoUpdate)", "", null)
            .forEach { assertFalse("status=$it", PrivacyOptionsPolicy.isVisible(it, isAdMobMode = true)) }
    }

    @Test
    fun hiddenInAppLovinModeEvenIfRequired() {
        assertFalse(PrivacyOptionsPolicy.isVisible("REQUIRED", isAdMobMode = false))
    }

    @Test
    fun staysHiddenAndDoesNotThrowWhenTheSdkIsNotConfigured() {
        assertFalse(PrivacyOptionsPolicy.isVisibleNow())
    }
}
