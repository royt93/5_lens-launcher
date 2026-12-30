package com.mckimquyen.ext

import android.app.Activity
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** A phone with neither a market nor a browser: the tap says so instead of crashing or doing nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class NoBrowserTest {
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }

    @Before
    fun nothingHandlesIntents() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
    }

    private fun toast(): String? {
        shadowOf(Looper.getMainLooper()).idle()
        return ShadowToast.getTextOfLatestToast()
    }

    @Test
    fun `rate app does not crash`() {
        activity.rateApp("com.mckimquyen.lenslauncher")
        assertEquals("App Not Found", toast())
    }

    @Test
    fun `a web link is not silently ignored`() {
        activity.openUrlInBrowser("https://example.com", "Privacy", false)
        assertEquals("App Not Found", toast())
    }
}
