package com.mckimquyen.feature.vip

import android.animation.ObjectAnimator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActVipManagementConfettiTest {

    private fun ActVipManagement.animator(name: String): ObjectAnimator? =
        ActVipManagement::class.java.getDeclaredField(name).apply { isAccessible = true }.get(this) as? ObjectAnimator

    private fun ActVipManagement.playConfetti() {
        ActVipManagement::class.java.getDeclaredMethod("playConfetti").apply { isAccessible = true }.invoke(this)
    }

    @Test
    fun `confetti ending while the screen is paused does not restart the endless animators`() {
        val controller = Robolectric.buildActivity(ActVipManagement::class.java).setup()
        val activity = controller.get()

        activity.playConfetti()
        controller.pause()
        assertFalse(activity.animator("shimmerAnimator")?.isStarted == true)

        assertNotNull(activity.animator("confettiAnimator"))
        activity.animator("confettiAnimator")?.end()

        assertFalse("shimmer must stay stopped while paused", activity.animator("shimmerAnimator")?.isStarted == true)
        assertFalse("pulse must stay stopped while paused", activity.animator("pulseAnimator")?.isStarted == true)
    }

    @Test
    fun `confetti ending while resumed still brings the endless animators back`() {
        val controller = Robolectric.buildActivity(ActVipManagement::class.java).setup()
        val activity = controller.get()

        activity.playConfetti()
        activity.animator("confettiAnimator")?.end()

        assertTrue(activity.animator("shimmerAnimator")?.isStarted == true)
        assertTrue(activity.animator("pulseAnimator")?.isStarted == true)
    }
}
