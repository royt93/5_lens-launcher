package com.mckimquyen.ui.settings

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.lang.ref.WeakReference

private class FakeAds(var vip: Boolean = false) : AdGateway {
    var consentCallback: (() -> Unit)? = null
    var splashCallback: (() -> Unit)? = null
    var consentRequests = 0
    var splashStarts = 0
    var interstitialLoads = 0
    var bannerLoads = 0
    var lastBanner: View? = null

    override fun requestConsent(activity: Activity, onResolved: () -> Unit) {
        consentRequests++
        consentCallback = onResolved
    }

    override fun startSplash(activity: Activity, onDone: () -> Unit) {
        splashStarts++
        splashCallback = onDone
    }

    override fun loadInterstitial(activity: Activity) {
        interstitialLoads++
    }

    override fun isVip(): Boolean = vip

    override fun loadBanner(activity: Activity, container: android.view.ViewGroup, label: TextView): View? {
        bannerLoads++
        return View(activity).also {
            container.addView(it)
            lastBanner = it
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class SettingsAdVipDelegateFlowTest {
    private lateinit var controller: ActivityController<Activity>
    private lateinit var activity: Activity
    private lateinit var overlay: FrameLayout
    private lateinit var container: FrameLayout
    private lateinit var label: TextView

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(Activity::class.java).setup()
        activity = controller.get()
        overlay = FrameLayout(activity).apply { visibility = View.VISIBLE }
        container = FrameLayout(activity)
        label = TextView(activity)
    }

    @After
    fun tearDown() {
        runCatching { controller.destroy() }
    }

    private fun looper() = shadowOf(android.os.Looper.getMainLooper())

    @Test
    fun aRecreatedActivityResolvesConsentWithoutStartingTheAppOpenSplash() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(
            activity, overlay, container, label,
            isNetworkAvailable = true, consentFlowEnabled = true, showSplash = false
        )
        ads.consentCallback!!.invoke()

        assertEquals("a theme or language recreate must not show a full-screen ad", 0, ads.splashStarts)
        assertTrue("consent still resolves so the banner can load", delegate.isConsentResolved)
        assertEquals(View.GONE, overlay.visibility)
        assertEquals(1, ads.interstitialLoads)
        assertEquals(1, ads.bannerLoads)
    }

    @Test
    fun aVipUserResolvesConsentWithoutTheSplashOverlay() {
        val ads = FakeAds(vip = true)
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        ads.consentCallback!!.invoke()

        assertEquals("a VIP user must not be put through the splash flow", 0, ads.splashStarts)
        assertTrue(delegate.isConsentResolved)
        assertEquals(View.GONE, overlay.visibility)
        assertEquals(0, ads.bannerLoads)
    }

    @Test
    fun aFreshLaunchStillStartsTheAppOpenSplashOnce() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        ads.consentCallback!!.invoke()

        assertEquals(1, ads.splashStarts)
    }

    @Test
    fun offlineStartDismissesTheOverlayAtOnceButStillSendsTheFirstConsentRequest() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = false, consentFlowEnabled = true)

        assertEquals("the UI must never wait on a network that is not there", View.GONE, overlay.visibility)
        assertEquals(
            "the SDK only retries consent after a request that failed, so the first one must be sent offline too",
            1,
            ads.consentRequests
        )
    }

    @Test
    fun offlineConsentRequestIsNotRepeatedByLaterResumes() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = false, consentFlowEnabled = true)

        repeat(3) { delegate.onResume(activity, container, label, isVip = false) }

        assertEquals(1, ads.consentRequests)
    }

    @Test
    fun offlineStartThatEndsWithTheSdkAnswerLoadsTheBannerOnceAndOnlyOnce() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = false, consentFlowEnabled = true)

        ads.consentCallback!!.invoke()
        ads.splashCallback!!.invoke()
        delegate.onResume(activity, container, label, isVip = false)

        assertEquals(1, ads.bannerLoads)
    }

    @Test
    fun withoutAStartedSdkTheOverlayIsDismissedAndNoConsentIsEverRequested() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = false)

        assertEquals(View.GONE, overlay.visibility)
        assertTrue(delegate.isConsentResolved)
        assertEquals(0, ads.consentRequests)
    }

    @Test
    fun onlineWaitsForTheConsentDecisionBeforeResolving() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)

        assertEquals(1, ads.consentRequests)
        assertFalse("nothing is decided yet", delegate.isConsentResolved)
        assertEquals(View.VISIBLE, overlay.visibility)

        ads.consentCallback!!.invoke()
        ads.splashCallback!!.invoke()

        assertTrue(delegate.isConsentResolved)
        assertEquals(View.GONE, overlay.visibility)
        assertEquals("a free user gets exactly one banner", 1, ads.bannerLoads)
    }

    @Test
    fun timeoutDismissesTheOverlayButNeverFakesAConsentDecision() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        looper().idleFor(java.time.Duration.ofMillis(SettingsAdVipDelegate.TIMEOUT_CONSENT_FALLBACK_MS + 1))

        assertEquals(View.GONE, overlay.visibility)
        assertFalse("a timeout is not consent: no banner may load because of it", delegate.isConsentResolved)
        delegate.onResume(activity, container, label, isVip = false)
        assertEquals(0, ads.bannerLoads)
    }

    @Test
    fun lateConsentAfterTimeoutStillResolvesNormally() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        looper().idleFor(java.time.Duration.ofMillis(SettingsAdVipDelegate.TIMEOUT_CONSENT_FALLBACK_MS + 1))
        ads.consentCallback!!.invoke()
        ads.splashCallback!!.invoke()

        assertTrue(delegate.isConsentResolved)
        assertEquals(1, ads.bannerLoads)
    }

    @Test
    fun vipUserNeverGetsABannerAndTheContainerIsHidden() {
        val ads = FakeAds(vip = true)
        val delegate = SettingsAdVipDelegate(ads)

        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        ads.consentCallback!!.invoke()

        assertEquals(0, ads.bannerLoads)
        assertEquals(View.GONE, container.visibility)
        assertEquals(View.GONE, label.visibility)
    }

    @Test
    fun destroyBeforeConsentCancelsTheTimeoutAndIgnoresLateCallbacks() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)

        delegate.onDestroy()
        looper().idleFor(java.time.Duration.ofMillis(SettingsAdVipDelegate.TIMEOUT_CONSENT_FALLBACK_MS + 1))
        ads.consentCallback?.invoke()
        ads.splashCallback?.invoke()

        assertFalse(delegate.isConsentResolved)
        assertEquals("the cancelled timeout must not run and touch the overlay", View.VISIBLE, overlay.visibility)
        assertEquals(0, ads.bannerLoads)
        assertEquals(0, ads.interstitialLoads)
    }

    @Test
    fun consentArrivingAfterTheActivityIsFinishedDoesNotTouchIt() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)

        activity.finish()
        ads.consentCallback!!.invoke()

        assertNull("no splash may start for a finishing activity", ads.splashCallback)
        assertFalse(delegate.isConsentResolved)
        assertEquals(0, ads.bannerLoads)
    }

    @Test
    fun resumeNeverStacksASecondBannerOnTheSameContainer() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.isConsentResolved = true

        repeat(5) { delegate.onResume(activity, container, label, isVip = false) }

        assertEquals(1, ads.bannerLoads)
        assertEquals(1, container.childCount)
    }

    @Test
    fun resumeReloadsABannerThatWasDetachedByTheSdk() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.isConsentResolved = true
        delegate.onResume(activity, container, label, isVip = false)
        container.removeAllViews()

        delegate.onResume(activity, container, label, isVip = false)

        assertEquals(2, ads.bannerLoads)
        assertEquals(1, container.childCount)
    }

    @Test
    fun becomingVipRemovesTheBannerAndHidesTheSlot() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.isConsentResolved = true
        delegate.onResume(activity, container, label, isVip = false)
        assertEquals(1, container.childCount)

        delegate.onResume(activity, container, label, isVip = true)

        assertEquals(0, container.childCount)
        assertNull(delegate.bannerView)
        assertEquals(View.GONE, container.visibility)
    }

    @Test
    fun pauseDoesNotForwardLifecycleToTheSdkBanner() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.isConsentResolved = true
        delegate.onResume(activity, container, label, isVip = false)

        delegate.onPause()

        assertNotNull("pause must not destroy the SDK-managed banner", delegate.bannerView)
        assertEquals(1, container.childCount)
    }

    @Test
    fun destroyedDelegateNeverLoadsAnotherBanner() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.isConsentResolved = true
        delegate.onDestroy()

        delegate.onResume(activity, container, label, isVip = false)

        assertEquals(0, ads.bannerLoads)
    }

    @Test
    fun callbacksHeldByTheSdkReferenceTheActivityAndViewsOnlyWeakly() {
        val ads = FakeAds()
        val delegate = SettingsAdVipDelegate(ads)
        delegate.checkShowAd(activity, overlay, container, label, isNetworkAvailable = true, consentFlowEnabled = true)
        ads.consentCallback!!.invoke()

        listOf(ads.consentCallback!!, ads.splashCallback!!).forEach { callback ->
            val strong = generateSequence<Class<*>>(callback.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }
                .onEach { it.isAccessible = true }
                .map { it.get(callback) }
                .filter { it is Activity || it is View || it is android.content.Context }
                .toList()
            assertTrue("SDK-held callback strongly retains ${strong.map { it?.javaClass?.simpleName }}", strong.isEmpty())
        }
    }
}
