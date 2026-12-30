package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

/** Two quick taps on empty space pin the focus; the same taps on an icon, too far apart or after a cancel do not. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewDoubleTapPinTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val ICON_PX = 48
        const val TAP_GAP_MS = 80L
        const val SETTLE_STEP_MS = 100L
        const val FEW_APPS = 2
        const val MANY_APPS = 40
        const val NEAR_EDGE_PX = 4f
        const val TAP_HOLD_MS = 10L
    }

    private lateinit var view: LensView
    private var clock = 10_000L

    private fun build(appCount: Int) {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until appCount).map { i ->
            App(id = i, packageName = "com.dtap.t$i", name = "T$i", label = "T $i", iconCacheKey = "dtapt#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
            measure(
                View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, SIZE_PX, SIZE_PX)
            draw(Canvas())
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_STEP_MS))
        view.draw(Canvas())
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun send(down: Long, action: Int, time: Long, x: Float, y: Float, drawAfter: Boolean = true) {
        val e = MotionEvent.obtain(down, time, action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
        if (drawAfter) view.draw(Canvas())
    }

    /** [frameBetween] false is a tap that lands before the view has drawn a frame for it (the selected index is still stale). */
    private fun tap(x: Float, y: Float, gapAfterMs: Long = TAP_GAP_MS, frameBetween: Boolean = true) {
        val down = clock
        send(down, MotionEvent.ACTION_DOWN, down, x, y, drawAfter = frameBetween)
        send(down, MotionEvent.ACTION_UP, down + TAP_HOLD_MS, x, y, drawAfter = frameBetween)
        clock += TAP_HOLD_MS + gapAfterMs
    }

    private fun emptyPoint(): Pair<Float, Float> = NEAR_EDGE_PX to view.height - NEAR_EDGE_PX

    private fun iconCentre(): Pair<Float, Float> {
        val r = Rect()
        assertTrue("positive control: a cell has bounds", view.getAppBounds(0, r))
        return r.exactCenterX() to r.exactCenterY()
    }

    private fun resize(width: Int, height: Int) = view.layout(0, 0, width, height)

    @Test
    fun rotatingTheScreenDropsThePin() {
        build(FEW_APPS)
        resize(SIZE_PX, 2 * SIZE_PX)
        view.toggleFocusLockAtForTest(SIZE_PX / 2f, SIZE_PX / 2f)
        assertTrue("positive control: pinned", view.isFocusPinnedForTest())

        resize(2 * SIZE_PX, SIZE_PX)

        assertFalse("the point now belongs to another place on the grid", view.isFocusPinnedForTest())
    }

    @Test
    fun aHeightChangeKeepsAPinThatIsStillOnScreenAndDropsOneThatIsNot() {
        build(FEW_APPS)
        resize(SIZE_PX, 2 * SIZE_PX)
        view.toggleFocusLockAtForTest(SIZE_PX / 2f, SIZE_PX / 2f)

        resize(SIZE_PX, SIZE_PX)
        assertTrue("still visible, for example while the keyboard is up", view.isFocusPinnedForTest())

        resize(SIZE_PX, SIZE_PX / 4)
        assertFalse("off screen", view.isFocusPinnedForTest())
    }

    @Test
    fun twoQuickTapsOnEmptySpacePinTheFocusThere() {
        build(FEW_APPS)
        val (x, y) = emptyPoint()
        tap(x, y)
        assertFalse("one tap is only a first tap", view.isFocusPinnedForTest())
        tap(x, y)
        assertTrue(view.isFocusPinnedForTest())
        assertNotNull(view.pinnedFocusForTest())
    }

    @Test
    fun twoQuickTapsOnAnIconNeverPin() {
        build(MANY_APPS)
        val (x, y) = iconCentre()
        tap(x, y)
        tap(x, y)
        assertFalse(view.isFocusPinnedForTest())
    }

    @Test
    fun tapsOnAnIconThatLandBeforeAnyFrameAreStillNotEmptySpace() {
        build(MANY_APPS)
        val (x, y) = iconCentre()
        tap(x, y, frameBetween = false)
        tap(x, y, frameBetween = false)
        assertFalse(view.isFocusPinnedForTest())
    }

    @Test
    fun tapsFurtherApartThanTheDoubleTapTimeoutNeverPin() {
        build(FEW_APPS)
        val (x, y) = emptyPoint()
        tap(x, y, gapAfterMs = ViewConfiguration.getDoubleTapTimeout() + TAP_GAP_MS)
        tap(x, y)
        assertFalse(view.isFocusPinnedForTest())
    }

    @Test
    fun aCancelBetweenTheTapsStillLetsAFreshPairPin() {
        build(FEW_APPS)
        val (x, y) = emptyPoint()
        tap(x, y)
        send(clock, MotionEvent.ACTION_CANCEL, clock, x, y)
        clock += TAP_GAP_MS
        assertFalse(view.isFocusPinnedForTest())
        tap(x, y)
        assertFalse("the tap before the cancel must not pair with this one", view.isFocusPinnedForTest())
        tap(x, y)
        assertTrue(view.isFocusPinnedForTest())
    }

    private fun shrinkToTwoAppsWithoutDrawing(): Pair<Float, Float> {
        val (x, y) = iconCentre()
        view.setApps(ArrayList((0 until FEW_APPS).map { i ->
            App(id = i, packageName = "com.dtap.t$i", name = "T$i", label = "T $i", iconCacheKey = "dtapt#$i")
        }))
        return x to y
    }

    @Test
    fun aTapPairStartingOnAStaleGridPinsOnlyOnTheThirdTap() {
        build(MANY_APPS)
        val (x, y) = shrinkToTwoAppsWithoutDrawing()
        tap(x, y)
        tap(x, y)
        assertFalse("the first tap hit-tested the old grid, so the second tap had nothing to pair with", view.isFocusPinnedForTest())
        tap(x, y)
        assertTrue("with the grid refreshed the next pair counts", view.isFocusPinnedForTest())
    }

    @Test
    fun afterAFrameHasRefreshedTheGridTheSamePointPinsOnTheSecondTap() {
        build(MANY_APPS)
        val (x, y) = shrinkToTwoAppsWithoutDrawing()
        view.draw(Canvas())
        tap(x, y)
        tap(x, y)
        assertTrue(view.isFocusPinnedForTest())
    }

    @Test
    fun aPausedHomeForgetsAHalfFinishedPair() {
        build(FEW_APPS)
        val (x, y) = emptyPoint()
        tap(x, y)
        view.clearFocusLockForPause()
        tap(x, y)
        assertFalse(view.isFocusPinnedForTest())
    }
}
