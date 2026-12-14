package com.mckimquyen.feature.vip

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.animation.ObjectAnimator
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Destroying the screen while the confetti plays must not restart the endless pulse/shimmer animators on its dead views. */
@RunWith(AndroidJUnit4::class)
class ActVipManagementAnimatorLeakWidgetTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private fun field(activity: ActVipManagement, name: String): ObjectAnimator? =
        ActVipManagement::class.java.getDeclaredField(name).apply { isAccessible = true }.get(activity) as ObjectAnimator?

    @Test
    fun recreateDuringConfettiLeavesNoRunningAnimatorsOnTheOldScreen() {
        lateinit var oldActivity: ActVipManagement
        ActivityScenario.launch(ActVipManagement::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity {
                oldActivity = it
                ActVipManagement::class.java.getDeclaredMethod("playConfetti").apply { isAccessible = true }.invoke(it)
            }
            scenario.recreate()
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        }
        assertNull("pulse animator must not be restarted after destroy", field(oldActivity, "pulseAnimator"))
        assertNull("shimmer animator must not be restarted after destroy", field(oldActivity, "shimmerAnimator"))
    }
}
