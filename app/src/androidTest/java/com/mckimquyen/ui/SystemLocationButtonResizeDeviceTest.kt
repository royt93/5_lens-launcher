package com.mckimquyen.ui

import android.os.Build
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.mckimquyen.ui.home.SystemLocationButton
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The system draws the button at the size it was asked for, so a new size has to be passed on (rotation, split screen). */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.CINNAMON_BUN)
class SystemLocationButtonResizeDeviceTest {
    @get:Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    @Test
    fun aNewSizeReachesTheSystemButton() {
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            var button: SystemLocationButton? = null
            scenario.onActivity { activity ->
                val view = SystemLocationButton(activity) {}
                activity.addContentView(view, ViewGroup.LayoutParams(FIRST_WIDTH_PX, BUTTON_HEIGHT_PX))
                button = view
            }
            awaitSize(scenario, { button }, FIRST_WIDTH_PX to BUTTON_HEIGHT_PX)

            scenario.onActivity {
                val view = requireNotNull(button)
                view.layoutParams = view.layoutParams.apply { width = SECOND_WIDTH_PX }
            }

            awaitSize(scenario, { button }, SECOND_WIDTH_PX to BUTTON_HEIGHT_PX)
        }
    }

    private fun awaitSize(scenario: ActivityScenario<ActSettings>, button: () -> SystemLocationButton?, size: Pair<Int, Int>) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        var sent: Pair<Int, Int>? = null
        while (sent != size && System.nanoTime() < deadline) {
            Thread.sleep(POLL_MS)
            scenario.onActivity { sent = button()?.systemButtonSize }
        }
        assertEquals(size, sent)
    }

    private companion object {
        const val FIRST_WIDTH_PX = 900
        const val SECOND_WIDTH_PX = 600
        const val BUTTON_HEIGHT_PX = 200
        const val WAIT_SECONDS = 10L
        const val POLL_MS = 100L
    }
}
