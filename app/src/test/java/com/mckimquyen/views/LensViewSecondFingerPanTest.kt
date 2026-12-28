package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import org.junit.After
import org.junit.Assert.assertEquals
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

/** UI-040: a pan must follow one finger by id, so lifting that finger cannot teleport the lens to another finger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewSecondFingerPanTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
        const val PAN_STEPS = 12
        const val PAN_STEP_PX = 6f
        const val SECOND_FINGER_FRACTION = 0.9f
        const val THIRD_FINGER_FRACTION = 0.1f
        const val MOVE_INTERVAL_MS = 16L
        const val SETTLE_STEP_MS = 100L
        const val MAX_DRIFT_PX = 20f
        const val FIRST_ID = 0
        const val SECOND_ID = 1
    }

    private lateinit var view: LensView
    private var downTime = 0L
    private var now = 0L

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.touch.t$i", name = "T$i", label = "T $i", iconCacheKey = "twofinger#$i")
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
        downTime = SystemClock.uptimeMillis()
        now = downTime
    }

    @After
    fun tearDown() {
        BitmapCache.clear()
    }

    private fun send(action: Int, vararg fingers: Triple<Int, Float, Float>) {
        now += MOVE_INTERVAL_MS
        val props = Array(fingers.size) { MotionEvent.PointerProperties().apply { id = fingers[it].first; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(fingers.size) { MotionEvent.PointerCoords().apply { x = fingers[it].second; y = fingers[it].third; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(downTime, now, action, fingers.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
        view.draw(Canvas())
    }

    private fun pointerAction(action: Int, index: Int) = action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    @Test
    fun liftingTheFirstFingerDuringAPanDoesNotMoveTheLensToTheSecondFinger() {
        var firstX = view.width / 2f
        var firstY = view.height / 2f
        val startX = firstX
        val startY = firstY
        send(MotionEvent.ACTION_DOWN, Triple(FIRST_ID, firstX, firstY))
        repeat(PAN_STEPS) {
            firstX += PAN_STEP_PX
            firstY += PAN_STEP_PX
            send(MotionEvent.ACTION_MOVE, Triple(FIRST_ID, firstX, firstY))
        }
        val (panX, panY) = view.touchCoordinatesForTest()
        assertTrue("positive control: the pan follows the first finger (x=$panX, y=$panY)", panX > startX && panY > startY)

        val first = Triple(FIRST_ID, firstX, firstY)
        val second = Triple(SECOND_ID, view.width * SECOND_FINGER_FRACTION, view.height * SECOND_FINGER_FRACTION)
        send(pointerAction(MotionEvent.ACTION_POINTER_DOWN, 1), first, second)
        send(MotionEvent.ACTION_MOVE, first, second)
        val (beforeX, beforeY) = view.touchCoordinatesForTest()

        send(pointerAction(MotionEvent.ACTION_POINTER_UP, 0), first, second)
        send(MotionEvent.ACTION_MOVE, second)
        val (afterX, afterY) = view.touchCoordinatesForTest()

        assertEquals("lens x must not jump to the second finger", beforeX, afterX, MAX_DRIFT_PX)
        assertEquals("lens y must not jump to the second finger", beforeY, afterY, MAX_DRIFT_PX)
    }

    @Test
    fun aNewFingerThatReusesTheFirstIdDoesNotMoveTheLensEither() {
        var firstX = view.width / 2f
        var firstY = view.height / 2f
        send(MotionEvent.ACTION_DOWN, Triple(FIRST_ID, firstX, firstY))
        repeat(PAN_STEPS) {
            firstX += PAN_STEP_PX
            firstY += PAN_STEP_PX
            send(MotionEvent.ACTION_MOVE, Triple(FIRST_ID, firstX, firstY))
        }
        val first = Triple(FIRST_ID, firstX, firstY)
        val second = Triple(SECOND_ID, view.width * SECOND_FINGER_FRACTION, view.height * SECOND_FINGER_FRACTION)
        send(pointerAction(MotionEvent.ACTION_POINTER_DOWN, 1), first, second)
        send(pointerAction(MotionEvent.ACTION_POINTER_UP, 0), first, second)
        val (beforeX, beforeY) = view.touchCoordinatesForTest()

        val third = Triple(FIRST_ID, view.width * THIRD_FINGER_FRACTION, view.height * THIRD_FINGER_FRACTION)
        send(pointerAction(MotionEvent.ACTION_POINTER_DOWN, 1), second, third)
        send(MotionEvent.ACTION_MOVE, second, third)
        val (afterX, afterY) = view.touchCoordinatesForTest()

        assertEquals("lens x must not follow a reused id", beforeX, afterX, MAX_DRIFT_PX)
        assertEquals("lens y must not follow a reused id", beforeY, afterY, MAX_DRIFT_PX)
    }
}
