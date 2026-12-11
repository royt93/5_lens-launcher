package com.mckimquyen.util

import android.app.Application
import com.mckimquyen.BuildConfig
import com.mckimquyen.feature.vip.ActVipManagement
import com.mckimquyen.feature.vip.VipKeys
import com.mckimquyen.ui.ActAbout
import com.mckimquyen.ui.ActHome
import com.mckimquyen.ui.ActSettings
import com.mckimquyen.ui.LensManagementActivity
import com.mckimquyen.ui.LensSettingsActivity
import com.mckimquyen.ui.SplashAct
import com.mckimquyen.views.SuperWebViewActivity
import com.roy.sdkadbmob.AdManager
import com.roy.sdkadbmob.AdSafetyLimits
import com.roy.sdkadbmob.ErrorReporter
import com.roy.sdkadbmob.PaidEventListener
import com.roy.sdkadbmob.adSdkConfig

object AdSdkInitializer {
    private const val LOG_TAG = "AdSdk"

    @Volatile
    private var started = false

    /**
     * App Open on resume is never shown over the launcher home or Settings. The first cold start still shows
     * one through the splash flow, which does not consult this list.
     */
    @JvmStatic
    fun appOpenExcludedActivities(): List<Class<out android.app.Activity>> = listOf(
        SplashAct::class.java,
        ActHome::class.java,
        ActSettings::class.java,
        ActAbout::class.java,
        LensManagementActivity::class.java,
        LensSettingsActivity::class.java,
        ActVipManagement::class.java,
        SuperWebViewActivity::class.java
    )

    /** False under tests and benchmark builds: screens must not wait for a consent flow that can never finish. */
    @JvmStatic
    fun isStarted(): Boolean = started

    /**
     * Always stores the config, because screens read AdManager state (VIP badge, banner slot) and the SDK throws
     * if it was never configured. [startSdk] false (tests, benchmark builds) never calls initialize(), so no
     * provider exists and no ad request can ever be made.
     */
    @JvmStatic
    fun initialize(application: Application, startSdk: Boolean = true) {
        TestDeviceHelper.configureTestDevices(application)

        val config = adSdkConfig(
            isEnableAdmob = BuildConfig.IS_ENABLE_ADMOB,
            isDebug = BuildConfig.DEBUG
        ) {
            admobAppOpenId = BuildConfig.ADMOB_APP_OPEN_ID
            admobInterstitialId = BuildConfig.ADMOB_INTERSTITIAL_ID
            admobBannerId = BuildConfig.ADMOB_BANNER_ID
            admobRewardedId = BuildConfig.ADMOB_REWARDED_ID
            applovinAppOpenId = BuildConfig.APPLOVIN_APP_OPEN_ID
            applovinInterstitialId = BuildConfig.APPLOVIN_INTERSTITIAL_ID
            applovinBannerId = BuildConfig.APPLOVIN_BANNER_ID
            applovinRewardedId = BuildConfig.APPLOVIN_REWARDED_ID
            applovinSdkKey = BuildConfig.APPLOVIN_SDK_KEY
            applovinPrivacyPolicyUrl = BuildConfig.PRIVACY_POLICY_URL
            vipKeySecret = BuildConfig.VIP_KEY_SECRET
            vipRedeemCodes = VipKeys.redeemCodes()
            appOpenExcludedActivities = appOpenExcludedActivities()
            skipAppOpenOnFirstEverLaunch = true
            grantRewardOnEarn = true
            safety = if (BuildConfig.DEBUG) AdSafetyLimits.TEST else AdSafetyLimits()
        }

        AdManager.setConfig(config)
        AdManager.paidEventListener = PaidEventListener { _, _, _, _, _ -> }
        AdManager.errorReporter = ErrorReporter { throwable, context ->
            android.util.Log.w(LOG_TAG, "[$context] ${throwable.javaClass.simpleName}")
        }
        if (!startSdk) return
        started = true
        AdManager.initialize(application) { success, gaid ->
            android.util.Log.d(LOG_TAG, "initialized=$success, gaidAvailable=${!gaid.isNullOrBlank()}")
            kotlin.Unit
        }
    }
}
