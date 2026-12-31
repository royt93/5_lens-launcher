package com.mckimquyen.ui

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.mckimquyen.R
import com.mckimquyen.ui.settings.AdGateway
import com.mckimquyen.ui.settings.SettingsAdVipDelegate
import com.mckimquyen.util.AdSdkInitializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A launch ad that arrives late would cover the home screen: the SDK does not check that Settings is still in front. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ActSettingsNoLaunchAdTest {

    private class RecordingAds : AdGateway {
        var consentResolved: (() -> Unit)? = null
        var splashStarts = 0
        var bannerLoads = 0
        override fun requestConsent(activity: Activity, onResolved: () -> Unit) { consentResolved = onResolved }
        override fun startSplash(activity: Activity, onDone: () -> Unit) { splashStarts++ }
        override fun loadInterstitial(activity: Activity) = Unit
        override fun isVip() = false
        override fun loadBanner(activity: Activity, container: ViewGroup, label: TextView): View {
            bannerLoads++
            return View(activity).also(container::addView)
        }
    }

    private val started = AdSdkInitializer::class.java.getDeclaredField("started").apply { isAccessible = true }

    @Before
    fun setUp() = started.set(null, true)

    @After
    fun tearDown() = started.set(null, false)

    @Test
    fun `the first opening of Settings starts no launch ad and waits behind no overlay`() {
        val ads = RecordingAds()
        val controller = Robolectric.buildActivity(ActSettings::class.java)
        ActSettings::class.java.getDeclaredField("adVipDelegate").apply { isAccessible = true }
            .set(controller.get(), SettingsAdVipDelegate(ads))

        controller.setup()

        val overlay = controller.get().findViewById<View>(R.id.flAdOpenApp)
        assertEquals("nothing is coming, so nothing to wait for", View.GONE, overlay.visibility)
        requireNotNull(ads.consentResolved).invoke()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, ads.splashStarts)
        assertEquals("positive control: the consent flow still ran and loads the banner", 1, ads.bannerLoads)
        // A screen left resumed stays registered for post-ad navigation and swallows the next test's target.
        controller.pause().stop().destroy()
    }
}
