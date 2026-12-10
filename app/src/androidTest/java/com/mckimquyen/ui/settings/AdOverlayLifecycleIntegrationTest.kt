package com.mckimquyen.ui.settings

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.ui.ActSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.ref.WeakReference

private class RecordingAds : AdGateway {
    var consentCallback: (() -> Unit)? = null
    var splashCallback: (() -> Unit)? = null
    var banners = 0

    override fun requestConsent(activity: Activity, onResolved: () -> Unit) { consentCallback = onResolved }
    override fun startSplash(activity: Activity, onDone: () -> Unit) { splashCallback = onDone }
    override fun loadInterstitial(activity: Activity) = Unit
    override fun isVip() = false
    override fun loadBanner(activity: Activity, container: android.view.ViewGroup, label: TextView): View? {
        banners++
        return View(activity).also { container.addView(it) }
    }
}

/** Interruption and network cases for the consent overlay, on a real Activity and a real main looper. */
@RunWith(AndroidJUnit4::class)
class AdOverlayLifecycleIntegrationTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private class Rig(val delegate: SettingsAdVipDelegate, val ads: RecordingAds, val overlay: FrameLayout, val container: FrameLayout, val label: TextView)

    private fun rig(activity: Activity, online: Boolean): Rig {
        val ads = RecordingAds()
        val delegate = SettingsAdVipDelegate(ads)
        val overlay = FrameLayout(activity).apply { visibility = View.VISIBLE }
        val container = FrameLayout(activity)
        val label = TextView(activity)
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            delegate.checkShowAd(activity, overlay, container, label, online)
        } else {
            activity.runOnUiThread { delegate.checkShowAd(activity, overlay, container, label, online) }
            instrumentation.waitForIdleSync()
        }
        return Rig(delegate, ads, overlay, container, label)
    }

    @Test
    fun rotationWhileConsentIsPendingDoesNotResolveOrLoadForTheDeadActivity() {
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            var rig: Rig? = null
            scenario.onActivity { rig = rig(it, online = true) }
            scenario.recreate()

            rig!!.ads.consentCallback?.invoke()
            instrumentation.waitForIdleSync()

            assertFalse("a destroyed activity must not be told consent resolved", rig!!.delegate.isConsentResolved && rig!!.ads.banners > 0)
            assertEquals(0, rig!!.ads.banners)
        }
    }

    @Test
    fun backgroundingAndReturningKeepsASingleBanner() {
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            var rig: Rig? = null
            scenario.onActivity { activity ->
                rig = rig(activity, online = false)
                repeat(3) { rig!!.delegate.onResume(activity, rig!!.container, rig!!.label, false) }
            }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            scenario.onActivity { rig!!.delegate.onResume(it, rig!!.container, rig!!.label, false) }

            assertEquals(1, rig!!.container.childCount)
            assertEquals(1, rig!!.ads.banners)
        }
    }

    @Test
    fun networkRestoredAfterAnOfflineStartRecoversWithoutDuplicateBanners() {
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            var rig: Rig? = null
            scenario.onActivity { rig = rig(it, online = false) }
            assertTrue(rig!!.delegate.isConsentResolved)

            scenario.onActivity { activity ->
                repeat(4) { rig!!.delegate.onResume(activity, rig!!.container, rig!!.label, false) }
            }
            assertEquals("offline start then resume must still produce exactly one banner", 1, rig!!.ads.banners)
        }
    }

    @Test
    fun theActivityBecomesCollectableAfterAFinishedOverlayFlowWithPendingSdkCallbacks() {
        var weak: WeakReference<Activity>? = null
        var ads: RecordingAds? = null
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            scenario.onActivity { activity ->
                weak = WeakReference(activity)
                ads = rig(activity, online = true).ads
            }
        }
        instrumentation.waitForIdleSync()
        val deadline = SystemClock.uptimeMillis() + COLLECT_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline && weak?.get() != null) {
            Runtime.getRuntime().gc()
            System.runFinalization()
            SystemClock.sleep(POLL_MS)
        }
        assertNull("the SDK still holds the finished activity through consent callbacks", weak?.get())
        assertTrue(ads?.consentCallback != null)
    }

    private companion object {
        const val COLLECT_TIMEOUT_MS = 10_000L
        const val POLL_MS = 100L
    }
}
