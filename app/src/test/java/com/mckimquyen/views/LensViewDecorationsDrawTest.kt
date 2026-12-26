package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import android.os.Vibrator
import android.widget.FrameLayout
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import com.mckimquyen.util.UtilSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.ArgumentMatchers.any
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The NEW dot, the notification badge and the light haptic pulse, observed on a recording canvas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewDecorationsDrawTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 6
        const val ICON_PX = 48
        const val FRESH = 0
        const val BADGED = 1
        const val SMALL_COUNT = 5
        const val HUGE_COUNT = 120
        const val CAPPED_LABEL = "99+"
    }

    private class RecordingCanvas : Canvas() {
        val circleRadii = ArrayList<Float>()
        val texts = ArrayList<String>()
        override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) { circleRadii += radius }
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { texts += text }
    }

    private lateinit var view: LensView
    private lateinit var settings: UtilSettings
    private var newTagRadius = 0f

    private fun apps(freshOpenCount: Long = 0L, badgeCount: Int = SMALL_COUNT) = ArrayList((0 until APP_COUNT).map { i ->
        App(
            id = i, packageName = "com.deco.t$i", name = "T$i", label = "T $i", iconCacheKey = "decot#$i",
            installDate = if (i == FRESH) System.currentTimeMillis() else 0L,
            openCount = if (i == FRESH) freshOpenCount else 1L,
            notificationCount = if (i == BADGED) badgeCount else 0
        )
    })

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps().forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        settings = UtilSettings(activity)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps())
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        newTagRadius = view.resources.getDimension(R.dimen.radius_new_app_tag)
        assertNotEquals(
            "positive control: the NEW dot is told apart from the touch ring by its radius",
            newTagRadius, view.resources.getDimension(R.dimen.radius_touch_selection)
        )
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun drawn() = RecordingCanvas().also { view.draw(it) }

    private fun newDots(canvas: RecordingCanvas) = canvas.circleRadii.count { it == newTagRadius }

    private fun badgeLabels(canvas: RecordingCanvas) =
        canvas.texts.filter { it == SMALL_COUNT.toString() || it == CAPPED_LABEL }

    @Test
    fun aFreshUnopenedAppGetsTheNewDotAndNoOtherAppDoes() {
        assertEquals(1, newDots(drawn()))
    }

    @Test
    fun anAppOpenedOnceLosesTheNewDot() {
        view.setApps(apps(freshOpenCount = 1L))
        assertEquals(0, newDots(drawn()))
    }

    @Test
    fun theNewDotFollowsItsSettingAndCleanLensMode() {
        settings.save(UtilSettings.KEY_SHOW_NEW_APP_TAG, false)
        assertEquals("setting off", 0, newDots(drawn()))
        settings.save(UtilSettings.KEY_SHOW_NEW_APP_TAG, true)
        assertEquals("positive control: back on", 1, newDots(drawn()))
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, true)
        assertEquals("clean lens hides it", 0, newDots(drawn()))
    }

    @Test
    fun aNotificationBadgeShowsTheCountAndIsCountedOncePerDraw() {
        val before = view.badgeDrawCallCount
        assertEquals(listOf(SMALL_COUNT.toString()), badgeLabels(drawn()))
        assertEquals(before + 1, view.badgeDrawCallCount)
    }

    @Test
    fun aHugeCountIsCappedAndAZeroCountDrawsNoBadge() {
        view.setApps(apps(badgeCount = HUGE_COUNT))
        assertEquals(listOf(CAPPED_LABEL), badgeLabels(drawn()))
        view.setApps(apps(badgeCount = 0))
        val before = view.badgeDrawCallCount
        assertTrue(badgeLabels(drawn()).isEmpty())
        assertEquals(before, view.badgeDrawCallCount)
    }

    @Test
    fun badgesFollowTheirSettingAndCleanLensMode() {
        settings.save(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES, false)
        assertTrue("setting off", badgeLabels(drawn()).isEmpty())
        settings.save(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES, true)
        assertEquals("positive control: back on", 1, badgeLabels(drawn()).size)
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, true)
        assertTrue("clean lens hides them", badgeLabels(drawn()).isEmpty())
    }

    @Test
    fun theLightPulseUsesTheClusterPulseLevelNotTheChosenOne() {
        val vibrator = mock(Vibrator::class.java)
        `when`(vibrator.hasVibrator()).thenReturn(true)
        view.vibratorProvider = { vibrator }
        val amplitudes = ArrayList<Int>()
        view.onHapticPerformed = { amplitudes += it }
        val pulse = SharpCluster.pulseIntensity(settings.getHapticIntensity())
        LensView::class.java.getDeclaredMethod("performLightHaptic").apply { isAccessible = true }.invoke(view)
        verify(vibrator).vibrate(any(android.os.VibrationEffect::class.java))
        assertEquals(listOf(pulse.amplitude), amplitudes)
    }

    @Test
    fun theLightPulseIsSilentWithoutAVibrator() {
        val vibrator = mock(Vibrator::class.java)
        `when`(vibrator.hasVibrator()).thenReturn(false)
        view.vibratorProvider = { vibrator }
        val amplitudes = ArrayList<Int>()
        view.onHapticPerformed = { amplitudes += it }
        LensView::class.java.getDeclaredMethod("performLightHaptic").apply { isAccessible = true }.invoke(view)
        assertTrue(amplitudes.isEmpty())
    }

    @Test
    fun theTouchRingIsDrawnAroundTheFingerOnlyWhileItsSettingIsOn() {
        val ringRadius = view.resources.getDimension(R.dimen.radius_touch_selection)
        view.setLensStateForTest(view.width / 2f, view.height / 2f, 0f, false)
        settings.save(UtilSettings.KEY_SHOW_TOUCH_SELECTION, false)
        assertTrue("setting off", drawn().circleRadii.none { it == ringRadius })
        settings.save(UtilSettings.KEY_SHOW_TOUCH_SELECTION, true)
        assertEquals("positive control: one ring while on", 1, drawn().circleRadii.count { it == ringRadius })
    }
}
