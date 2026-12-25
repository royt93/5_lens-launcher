package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Looper
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Which centre drawGrid warps the grid around, and which one the optical effects read: finger, pin, tilt, lagged or snapped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewDrawGridCentreTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 24
        const val ICON_PX = 48
        const val TILT_PX = 120f
        const val PIN_X_FRACTION = 0.7f
        const val PIN_Y_FRACTION = 0.3f
        const val OFF_CENTRE_PX = 9f
        const val SLOW_DP_PER_S = 1f
        const val FAST_DP_PER_S = 5_000f
        const val LAG_OFFSET_PX = 150f
        const val EPSILON = 0.01f
    }

    private lateinit var view: LensView
    private var touchX = 0f
    private var touchY = 0f
    private var pinX = 0f
    private var pinY = 0f

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.centre.t$i", name = "T$i", label = "T $i", iconCacheKey = "centret#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        view.draw(Canvas())
        touchX = view.width / 2f + OFF_CENTRE_PX
        touchY = view.height / 2f + OFF_CENTRE_PX
        pinX = view.width * PIN_X_FRACTION
        pinY = view.height * PIN_Y_FRACTION
        assertTrue("positive control: the grid is laid out, got ${view.baseRectsForTest().size} cells", view.baseRectsForTest().size > 1)
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun widest(rects: List<RectF>) = rects.maxOf { it.width() }

    private fun idleRects(): List<RectF> {
        view.draw(Canvas())
        return view.drawnRectsForTest()
    }

    @Test
    fun anIdleLensDrawsEveryIconAtItsBaseSize() {
        val base = view.baseRectsForTest().first().width()
        assertEquals(base, widest(idleRects()), EPSILON)
    }

    @Test
    fun aTiltOffsetWarpsTheIdleLensAndClearingItRestoresTheGrid() {
        val base = view.baseRectsForTest().first().width()
        view.setTiltOffset(TILT_PX, TILT_PX)
        assertTrue("tilt must magnify some icon", widest(idleRects()) > base + EPSILON)
        view.clearTiltOffset()
        assertEquals(base, widest(idleRects()), EPSILON)
    }

    @Test
    fun aNonFiniteTiltOffsetIsIgnored() {
        val base = view.baseRectsForTest().first().width()
        view.setTiltOffset(Float.NaN, 0f)
        view.setTiltOffset(0f, Float.POSITIVE_INFINITY)
        assertEquals(base, widest(idleRects()), EPSILON)
    }

    @Test
    fun aPinnedFocusWarpsTheLensAroundThePinWithNoFingerDown() {
        val base = view.baseRectsForTest().first().width()
        assertTrue(view.toggleFocusLockAt(pinX, pinY))
        val rects = idleRects()
        assertTrue("pin must magnify icons near it", widest(rects) > base + EPSILON)
        val biggest = rects.maxByOrNull { it.width() }!!
        assertTrue("the biggest icon sits near the pin", Math.hypot((biggest.centerX() - pinX).toDouble(), (biggest.centerY() - pinY).toDouble()) < view.width / 2.0)
        assertTrue(view.toggleFocusLockAt(10f, 10f))
        assertEquals("releasing the pin restores the grid", base, widest(idleRects()), EPSILON)
    }

    @Test
    fun theFingerWinsOverATiltOffset() {
        view.setTiltOffset(TILT_PX, TILT_PX)
        view.setLensStateForTest(touchX, touchY, 1f, false)
        view.draw(Canvas())
        val (ox, oy) = view.opticalCentreForTest()
        assertEquals(touchX, ox, EPSILON)
        assertEquals(touchY, oy, EPSILON)
    }

    @Test
    fun inertiaMakesTheOpticalCentreFollowTheLaggedPointNotTheFinger() {
        view.setLensStateForTest(touchX, touchY, 1f, false)
        view.draw(Canvas())
        assertEquals("positive control: without inertia the centre is the finger", touchX, view.opticalCentreForTest().first, EPSILON)
        val lagX = touchX - LAG_OFFSET_PX
        view.setInertiaStateForTest(true, true, lagX, touchY)
        view.draw(Canvas())
        assertNotEquals(touchX, view.opticalCentreForTest().first, EPSILON)
        assertTrue("the centre sits between the lagged point and the finger", view.opticalCentreForTest().first in lagX..touchX)
    }

    @Test
    fun aSlowPanPullsTheOpticalCentreTowardsTheNearestIconAndAFastOneDoesNot() {
        view.setLensStateForTest(touchX, touchY, 1f, false)
        view.setSnapStateForTest(enabled = true, panning = true, speedDpPerS = FAST_DP_PER_S)
        view.draw(Canvas())
        assertEquals("a fast pan keeps the finger", touchX, view.opticalCentreForTest().first, EPSILON)
        assertEquals(touchY, view.opticalCentreForTest().second, EPSILON)
        view.setSnapStateForTest(enabled = true, panning = true, speedDpPerS = SLOW_DP_PER_S)
        view.draw(Canvas())
        val (sx, sy) = view.opticalCentreForTest()
        assertTrue("a slow pan moves the centre off the finger", sx != touchX || sy != touchY)
        view.setSnapStateForTest(enabled = false, panning = true, speedDpPerS = SLOW_DP_PER_S)
        view.draw(Canvas())
        assertEquals("snap off restores the finger", touchX, view.opticalCentreForTest().first, EPSILON)
        assertFalse(view.drawnRectsForTest().isEmpty())
    }

    @Test
    fun aPinnedFocusWithPeakingOnOutlinesIconsAndWithPeakingOffDoesNot() {
        view.focusPeakingEnabled = false
        view.toggleFocusLockAt(pinX, pinY)
        view.focusPeakingEnabled = false
        view.draw(Canvas())
        assertEquals("positive control: peaking off draws no outlines", 0, view.focusPeakingRingsForTest)
        view.focusPeakingEnabled = true
        view.draw(Canvas())
        assertTrue("peaking on outlines some icon around the pin", view.focusPeakingRingsForTest > 0)
        assertEquals("a pin has no transition, so it is fully opaque", 255, view.focusPeakingAlphaForTest)
    }
}
