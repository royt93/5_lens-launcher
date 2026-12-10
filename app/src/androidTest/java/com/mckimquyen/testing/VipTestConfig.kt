package com.mckimquyen.testing

import com.mckimquyen.BuildConfig
import com.mckimquyen.feature.vip.VipKeys
import com.roy.sdkadbmob.AdManager
import com.roy.sdkadbmob.adSdkConfig

/** SDK config for VIP tests only: no ad unit IDs, so nothing can request an ad. */
object VipTestConfig {
    /** The SDK keeps its single-use redeem ledger in this prefs file (see AD_PROMPT_AOS.MD, scratch-card risks). */
    private const val SDK_PREFS_FILE = "loitp_admob"

    /** A redeem code works once per device, so a test that redeems must start from an empty ledger. */
    fun resetRedeemLedger() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(SDK_PREFS_FILE, android.content.Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** The SDK backs off after wrong codes (anti brute force); a wrong-code test must not throttle the next test. */
    fun resetActivationBackoff() {
        val getter = AdManager.javaClass.methods.singleOrNull { it.name.startsWith("getVipActivationBackoff") }
            ?: error("SDK no longer exposes the VIP activation backoff; update this fixture to the new SDK API")
        (getter.invoke(AdManager) as com.roy.sdkadbmob.BackoffController).onSuccess()
    }

    fun install() {
        resetRedeemLedger()
        resetActivationBackoff()
        AdManager.setConfig(
            adSdkConfig(isEnableAdmob = true, isDebug = true) {
                vipKeySecret = BuildConfig.VIP_KEY_SECRET
                vipRedeemCodes = VipKeys.redeemCodes()
            }
        )
    }

    val threeDayCode: String get() = BuildConfig.VIP_LEGACY_3D_CODE.uppercase()
    val thirtyDayCode: String get() = BuildConfig.VIP_LEGACY_30D_CODE.uppercase()
}
