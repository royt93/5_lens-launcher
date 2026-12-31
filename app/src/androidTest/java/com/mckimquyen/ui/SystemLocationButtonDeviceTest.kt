package com.mckimquyen.ui

import android.os.Build
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.mckimquyen.ui.home.SystemLocationButton
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The platform button exists on Android 17 only, so only a device can show that the system accepts our request. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN)
class SystemLocationButtonDeviceTest {
    @get:Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    @Test
    fun theSystemDrawsTheButtonIntoOurSurface() {
        val failed = AtomicBoolean(false)
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            var button: SystemLocationButton? = null
            scenario.onActivity { activity ->
                val view = SystemLocationButton(activity) { granted -> if (granted == null) failed.set(true) }
                activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, BUTTON_HEIGHT_PX))
                button = view
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
            var drawn = false
            while (!drawn && !failed.get() && System.nanoTime() < deadline) {
                Thread.sleep(POLL_MS)
                scenario.onActivity { drawn = button?.isShowingSystemButton == true }
            }
            assertFalse("the system refused the session", failed.get())
            assertTrue("the system button never arrived", drawn)
        }
    }

    private companion object {
        const val BUTTON_HEIGHT_PX = 200
        const val WAIT_SECONDS = 10L
        const val POLL_MS = 100L
    }
}
