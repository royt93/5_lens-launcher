package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Two-finger pinch and the pinned-ring rotate sweep, driven by real MotionEvents through `onTouchEvent`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewPinchRingTouchTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 6
        const val ICON_PX = 48
        const val CENTRE = 500f
        const val RING_RADIUS_PX = 120f
        const val SWEEP_STEP_DEG = 10
        const val SWEEP_MOVES = 8
        const val MOVE_INTERVAL_MS = 15L
        const val FINGER_GAP_PX = 100f
        const val SPREAD_STEPS = 6
        const val SPREAD_STEP_PX = 40f
        const val PINCH_Y = 300f
    }

    private lateinit var view: LensView
    private val curvature = ArrayList<Pair<Float, Boolean>>()
    private val rings = ArrayList<RingRotationRequest>()
    private val baseOrder = (0 until APP_COUNT).map { "com.pr.t$it" }
    private var downTime = 1_000L

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.pr.t$i", name = "T$i", label = "T $i", iconCacheKey = "prt#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val parent = FrameLayout(activity)
        activity.setContentView(parent)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
            onCurvatureAdjustedListener = OnCurvatureAdjustedListener { value, final -> curvature += value to final }
            onRingRotatedListener = OnRingRotatedListener { rings += it }
        }
        parent.addView(view, FrameLayout.LayoutParams(SIZE_PX, SIZE_PX))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, SIZE_PX, SIZE_PX)
        view.draw(Canvas())
        assertEquals("positive control: base order", baseOrder, shown())
    }

    private fun shown() = view.displayedApps.map { it.packageName }

    private fun send(action: Int, time: Long, vararg points: Pair<Float, Float>): Boolean {
        val props = Array(points.size) { MotionEvent.PointerProperties().apply { id = it; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(points.size) { MotionEvent.PointerCoords().apply { x = points[it].first; y = points[it].second; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(downTime, time, action, points.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        val handled = view.dispatchTouchEvent(e)
        e.recycle()
        return handled
    }

    private val pointerDown1 = MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
    private val pointerUp1 = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    /** Both fingers down about [PINCH_Y], then spread apart in [SPREAD_STEPS] moves. Returns the time of the last event. */
    private fun startPinchAndSpread(): Long {
        var t = downTime
        val left = CENTRE - FINGER_GAP_PX / 2 to PINCH_Y
        val right = CENTRE + FINGER_GAP_PX / 2 to PINCH_Y
        send(MotionEvent.ACTION_DOWN, t, left)
        t += MOVE_INTERVAL_MS
        send(pointerDown1, t, left, right)
        for (i in 1..SPREAD_STEPS) {
            t += MOVE_INTERVAL_MS
            send(
                MotionEvent.ACTION_MOVE, t,
                left.first - i * SPREAD_STEP_PX to PINCH_Y, right.first + i * SPREAD_STEP_PX to PINCH_Y
            )
        }
        return t
    }

    private fun pinTheFocusAtTheCentre() {
        assertTrue(view.toggleFocusLockAt(CENTRE, CENTRE))
        assertTrue("positive control: pinned", view.isFocusPinnedForTest())
    }

    private fun arcPoint(deg: Int) =
        CENTRE + RING_RADIUS_PX * cos(Math.toRadians(deg.toDouble())).toFloat() to
            CENTRE + RING_RADIUS_PX * sin(Math.toRadians(deg.toDouble())).toFloat()

    /** Finger on the pin's ring at 0 degrees, then clockwise on screen in [SWEEP_STEP_DEG] steps. Returns the last time. */
    private fun sweepAroundThePin(moves: Int = SWEEP_MOVES): Long {
        var t = downTime
        send(MotionEvent.ACTION_DOWN, t, arcPoint(0))
        for (i in 1..moves) {
            t += MOVE_INTERVAL_MS
            send(MotionEvent.ACTION_MOVE, t, arcPoint(i * SWEEP_STEP_DEG))
        }
        return t
    }

    @Test
    fun spreadingTwoFingersRaisesTheCurvatureLiveAndReportsTheFinalValueOnce() {
        val last = startPinchAndSpread()
        assertEquals(LensGestureState.PINCHING, view.gestureState)
        assertTrue("positive control: the harness reached a pinch and the detector fired", curvature.isNotEmpty())
        assertTrue("live reports are not final", curvature.all { !it.second })
        val live = view.liveDistortionFactor
        assertNotNull(live)
        val before = com.mckimquyen.util.UtilSettings(RuntimeEnvironment.getApplication()).getDistortionFactor(view.lensId)
        assertTrue("spreading grows the factor beyond the stored $before", live!! > before)
        send(pointerUp1, last + MOVE_INTERVAL_MS, CENTRE - FINGER_GAP_PX / 2 - SPREAD_STEPS * SPREAD_STEP_PX to PINCH_Y,
            CENTRE + FINGER_GAP_PX / 2 + SPREAD_STEPS * SPREAD_STEP_PX to PINCH_Y)
        send(MotionEvent.ACTION_UP, last + 2 * MOVE_INTERVAL_MS, CENTRE - FINGER_GAP_PX / 2 - SPREAD_STEPS * SPREAD_STEP_PX to PINCH_Y)
        val finals = curvature.filter { it.second }
        assertEquals("the final value is reported exactly once", 1, finals.size)
        assertEquals(live, finals.single().first, 0f)
        assertEquals(LensGestureState.IDLE, view.gestureState)
    }

    @Test
    fun aSecondFingerWhileAlreadyPanningDoesNotTurnIntoAPinch() {
        val left = CENTRE to PINCH_Y
        send(MotionEvent.ACTION_DOWN, downTime, left)
        send(MotionEvent.ACTION_MOVE, downTime + MOVE_INTERVAL_MS, CENTRE to PINCH_Y + 3 * SPREAD_STEP_PX)
        assertEquals("positive control: the drag became a pan", LensGestureState.PANNING, view.gestureState)
        send(pointerDown1, downTime + 2 * MOVE_INTERVAL_MS, CENTRE to PINCH_Y + 3 * SPREAD_STEP_PX, CENTRE + FINGER_GAP_PX to PINCH_Y)
        assertEquals(LensGestureState.PANNING, view.gestureState)
        assertTrue(curvature.isEmpty())
    }

    @Test
    fun cancellingAPinchStillReportsTheFinalValue() {
        val last = startPinchAndSpread()
        assertTrue("positive control: live values flowed", curvature.isNotEmpty())
        send(MotionEvent.ACTION_CANCEL, last + MOVE_INTERVAL_MS, CENTRE to PINCH_Y)
        assertEquals(LensGestureState.IDLE, view.gestureState)
        assertTrue("cancel reports the final value so the pending curvature is stored", curvature.last().second)
    }

    @Test
    fun sweepingAFingerAroundThePinPreviewsTheRotatedOrderThenAsksTheHostOnRelease() {
        pinTheFocusAtTheCentre()
        val last = sweepAroundThePin()
        assertTrue("positive control: the sweep was read as a rotation", view.isRingRotatingForTest())
        val expected = baseOrder.drop(2) + baseOrder.take(2)
        assertEquals("80 degrees is two 30-degree steps", expected, shown())
        assertTrue("nothing is stored before the finger lifts", rings.isEmpty())
        send(MotionEvent.ACTION_UP, last + MOVE_INTERVAL_MS, arcPoint(SWEEP_MOVES * SWEEP_STEP_DEG))
        assertEquals(expected, rings.single().apps.map { it.packageName })
        assertFalse(view.isRingRotatingForTest())
        assertNotNull(view.ringPendingTokenForTest())
    }

    @Test
    fun aStraightDragFromThePinIsAPanAndNeverRotates() {
        pinTheFocusAtTheCentre()
        var t = downTime
        send(MotionEvent.ACTION_DOWN, t, arcPoint(0))
        for (i in 1..SWEEP_MOVES) {
            t += MOVE_INTERVAL_MS
            send(MotionEvent.ACTION_MOVE, t, arcPoint(0).first + i * SPREAD_STEP_PX to arcPoint(0).second)
        }
        assertFalse(view.isRingRotatingForTest())
        assertEquals(baseOrder, shown())
        send(MotionEvent.ACTION_UP, t + MOVE_INTERVAL_MS, arcPoint(0).first + SWEEP_MOVES * SPREAD_STEP_PX to arcPoint(0).second)
        assertTrue(rings.isEmpty())
    }

    @Test
    fun withoutAPinTheSameSweepNeverRotates() {
        sweepAroundThePin()
        assertFalse(view.isRingRotatingForTest())
        assertEquals(baseOrder, shown())
    }

    @Test
    fun aSecondFingerDuringTheSweepRestoresTheOrderAndStoresNothing() {
        pinTheFocusAtTheCentre()
        val last = sweepAroundThePin()
        assertTrue("positive control: previewing", view.isRingRotatingForTest())
        send(pointerDown1, last + MOVE_INTERVAL_MS, arcPoint(SWEEP_MOVES * SWEEP_STEP_DEG), 10f to 10f)
        assertFalse(view.isRingRotatingForTest())
        assertEquals(baseOrder, shown())
        assertTrue(rings.isEmpty())
    }

    @Test
    fun aCancelledSweepLeavesNoPreviewBehind() {
        pinTheFocusAtTheCentre()
        val last = sweepAroundThePin()
        assertTrue("positive control: previewing", view.isRingRotatingForTest())
        send(MotionEvent.ACTION_CANCEL, last + MOVE_INTERVAL_MS, arcPoint(SWEEP_MOVES * SWEEP_STEP_DEG))
        assertFalse(view.isRingRotatingForTest())
        assertNull(view.ringPendingTokenForTest())
        assertTrue("a cancel is not a release, nothing is stored", rings.isEmpty())
    }

    private class TextCanvas : Canvas() {
        val texts = ArrayList<String>()
        var pills = 0
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { texts += text }
        override fun drawRoundRect(rect: android.graphics.RectF, rx: Float, ry: Float, paint: Paint) { pills++ }
    }

    private fun drawAndRecord() = TextCanvas().also { view.draw(it) }

    @Test
    fun theCurvatureHudShowsTheLiveFactorOnlyWhileTheFingersAreDown() {
        assertTrue("positive control: idle draws no HUD", drawAndRecord().texts.none { it.endsWith("x") && it.first().isDigit() })
        val last = startPinchAndSpread()
        val live = requireNotNull(view.liveDistortionFactor)
        val during = drawAndRecord()
        assertEquals(String.format(Locale.US, "%.1fx", live), during.texts.single { it.endsWith("x") && it.first().isDigit() })
        assertEquals("one pill behind the text", 1, during.pills)
        send(MotionEvent.ACTION_CANCEL, last + MOVE_INTERVAL_MS, CENTRE to PINCH_Y)
        assertTrue("the HUD goes away with the gesture", drawAndRecord().texts.none { it.endsWith("x") && it.first().isDigit() })
    }
}
