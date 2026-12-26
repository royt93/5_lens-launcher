package com.mckimquyen.ui

import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.views.LensView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * FISH-029: focus lock is a Home-session visual aid. It must survive nothing: not a pause, not a recreate.
 * Runs against the real ActHome; DeviceStateGuard restores the prefs/apps the Activity touches.
 */
@RunWith(AndroidJUnit4::class)
class ActHomeFocusLockLifecycleTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** The grid fills the screen on a device with hundreds of apps, so the middle of the view is only sometimes a gap. */
    private fun emptyPoint(view: LensView): Pair<Float, Float> {
        val bounds = android.graphics.Rect()
        val count = view.displayedApps.size
        fun occupied(px: Int, py: Int) = (0 until count).any { view.getAppBounds(it, bounds) && bounds.contains(px, py) }
        val midX = (view.width / 2f).toInt()
        val midY = (view.height * EMPTY_SPACE_Y_FRACTION).toInt()
        for (radius in 0..maxOf(view.width, view.height) step SEARCH_STEP_PX) {
            for (dx in -radius..radius step SEARCH_STEP_PX) for (dy in -radius..radius step SEARCH_STEP_PX) {
                if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != radius) continue
                val px = midX + dx
                val py = midY + dy
                if (px in 0 until view.width && py in 0 until view.height && !occupied(px, py)) return px.toFloat() to py.toFloat()
            }
        }
        throw AssertionError("no empty point in a ${view.width}x${view.height} lens holding $count apps")
    }

    private var lastTapPoint: Pair<Float, Float>? = null
    private val lastUpTimes = ArrayList<Long>()
    private val lastDownToUp = ArrayList<Long>()

    /**
     * The grid used for hit-testing is rebuilt by the next draw, and after a resume the app list can change size first, so a
     * point chosen from the cached rects can sit on an icon of the old grid. Draw first, pick the point and tap in the same
     * main-thread step, so the point and the hit test use the same geometry.
     */
    private fun doubleTapEmptySpace(view: LensView) {
        lastUpTimes.clear()
        repeat(2) {
            instrumentation.runOnMainSync {
                view.draw(Canvas())
                val (x, y) = emptyPoint(view)
                lastTapPoint = x to y
                val down = SystemClock.uptimeMillis()
                view.dispatchTouchEvent(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
                view.draw(Canvas())
                val up = SystemClock.uptimeMillis()
                view.dispatchTouchEvent(MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, x, y, 0))
                lastUpTimes += up
                lastDownToUp += up - down
            }
            SystemClock.sleep(TAP_GAP_MS)
        }
    }

    /** TEST-004: on a failure, say whether the tapped view is still the live one and whether the tap point is really empty. */
    private fun tapDiagnostics(scenario: ActivityScenario<ActHome>, view: LensView): String {
        var current: LensView? = null
        scenario.onActivity { current = it.lensViews }
        val bounds = android.graphics.Rect()
        val hit = (0 until view.displayedApps.size).firstOrNull {
            view.getAppBounds(it, bounds) && bounds.contains((view.width / 2f).toInt(), (view.height * EMPTY_SPACE_Y_FRACTION).toInt())
        }
        fun field(name: String) = try {
            LensView::class.java.getDeclaredField(name).apply { isAccessible = true }.get(view)
        } catch (e: ReflectiveOperationException) { "n/a" }
        val tapPoint = lastTapPoint
        return "sameView=${current === view} attached=${view.isAttachedToWindow} size=${view.width}x${view.height} " +
            "apps=${view.displayedApps.size} centreIcon=$hit tapPoint=$tapPoint " +
            "firstEmptyTap=${field("mFirstEmptyTap")} eligible=${field("mCurrentTapEligible")} second=${field("mCurrentTapSecond")} " +
            "moving=${field("mMoving")} longPress=${field("mLongPressTriggered")} selectIndex=${field("mSelectIndex")} " +
            "ring=${field("mRingPhase")} state=${view.gestureState} lensId=${view.lensId} " +
            "upToUpMs=${lastUpTimes.zipWithNext { a, b -> b - a }} downToUpMs=$lastDownToUp " +
            "doubleTapTimeoutMs=${android.view.ViewConfiguration.getDoubleTapTimeout()}"
    }

    private fun activeLensView(scenario: ActivityScenario<ActHome>): LensView {
        var view: LensView? = null
        scenario.onActivity { view = it.lensViews }
        return requireNotNull(view)
    }

    private fun awaitLaidOut(scenario: ActivityScenario<ActHome>): LensView {
        val deadline = SystemClock.uptimeMillis() + WAIT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync()
            var view: LensView? = null
            scenario.onActivity { view = it.lensViews }
            if (view != null && view!!.width > 0 && view!!.height > 0) return view!!
            SystemClock.sleep(POLL_MS)
        }
        return activeLensView(scenario)
    }

    @Test fun pausingHomeClearsAPinnedFocus() {
        ActivityScenario.launch(ActHome::class.java).use { scenario ->
            val view = awaitLaidOut(scenario)
            assertNotNull(view)
            instrumentation.runOnMainSync { assertTrue(view.toggleFocusLockAtForTest(view.width / 2f, view.height / 2f)) }
            assertTrue(view.isFocusPinnedForTest())

            scenario.moveToState(Lifecycle.State.STARTED)
            instrumentation.waitForIdleSync()

            assertFalse("Home pause must clear focus lock", view.isFocusPinnedForTest())
        }
    }

    @Test fun aPendingFirstTapDoesNotSurviveAPause() {
        ActivityScenario.launch(ActHome::class.java).use { scenario ->
            val view = awaitLaidOut(scenario)
            instrumentation.runOnMainSync { view.dispatchTouchEvent(MotionEvent.obtain(1, 1, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)) }
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            instrumentation.waitForIdleSync()
            assertFalse(view.isFocusPinnedForTest())
            // one tap after resume must not pair with anything from before the pause
            doubleTapEmptySpace(view)
            assertTrue("a fresh double tap after resume still pins; ${tapDiagnostics(scenario, view)}", view.isFocusPinnedForTest())
        }
    }

    private companion object {
        const val EMPTY_SPACE_Y_FRACTION = 0.5f
        const val TAP_GAP_MS = 80L
        const val SEARCH_STEP_PX = 4
        const val WAIT_MS = 8_000L
        const val POLL_MS = 100L
    }
}
