package com.mckimquyen.ui.settings

import com.roy.sdkadbmob.AdManager

/** Decides whether the "Privacy options" row is shown, from the UMP requirement status the SDK reports. */
object PrivacyOptionsPolicy {
    private const val REQUIRED = "REQUIRED"

    @JvmStatic
    fun isVisible(requirement: String?, isAdMobMode: Boolean): Boolean =
        isAdMobMode && requirement.equals(REQUIRED, ignoreCase = true)

    /**
     * The SDK is deliberately not configured under tests and benchmark builds, and reading its config
     * then throws; the row must simply stay hidden instead of crashing Settings.
     */
    @JvmStatic
    fun isVisibleNow(): Boolean = runCatching {
        isVisible(AdManager.getPrivacyDiagnostics().privacyOptionsRequirement, AdManager.isEnableAdmob)
    }.getOrDefault(false)
}
