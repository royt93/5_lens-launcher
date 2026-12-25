package com.mckimquyen.views

import android.app.Activity
import com.mckimquyen.R
import com.mckimquyen.gesture.EdgeSwipeDirection
import com.mckimquyen.util.UtilSettings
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
import org.robolectric.annotation.Config

/** A11Y-003: the accessibility actions reach the same listeners the touch gestures use. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewGestureActionsTest {
    private lateinit var view: LensView
    private lateinit var helper: LensAccessibilityHelper

    @Before
    fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity)
        helper = requireNotNull(view.getAccessibilityHelper()) { "positive control: the helper is installed" }
    }

    @Test
    fun searchActionFiresTheSearchSwipeListener() {
        var searches = 0
        assertFalse("no listener yet, nothing to open", helper.testPerformActionForHost(R.id.action_open_search))
        view.onSearchSwipeDownListener = OnSearchSwipeDownListener { searches++ }
        assertTrue(helper.testPerformActionForHost(R.id.action_open_search))
        assertEquals(1, searches)
    }

    @Test
    fun lensSwitchActionsFireTheEdgeSwipeListenerOnlyWhenAnotherLensExists() {
        val seen = ArrayList<EdgeSwipeDirection>()
        view.onEdgeSwipeListener = OnEdgeSwipeListener { seen += it }
        assertFalse(helper.testPerformActionForHost(R.id.action_next_lens))
        assertTrue("a single lens never switches", seen.isEmpty())
        view.setHasOtherLenses(true)
        assertTrue(helper.testPerformActionForHost(R.id.action_next_lens))
        assertTrue(helper.testPerformActionForHost(R.id.action_previous_lens))
        assertEquals(listOf(EdgeSwipeDirection.NEXT, EdgeSwipeDirection.PREVIOUS), seen)
    }

    @Test
    fun menuActionFiresTheEmptySpaceLongPressListenerAtTheCentre() {
        view.layout(0, 0, 400, 800)
        var at: Pair<Float, Float>? = null
        view.onEmptySpaceLongPressListener = OnEmptySpaceLongPressListener { x, y -> at = x to y }
        assertTrue(helper.testPerformActionForHost(R.id.action_open_lens_menu))
        assertEquals(200f to 400f, at)
    }

    @Test
    fun curvatureActionsStepByTheSamePinchRuleAndEndLikeAFinishedPinch() {
        val finished = ArrayList<Float>()
        view.onCurvatureAdjustedListener = OnCurvatureAdjustedListener { value, done -> if (done) finished += value }
        val start = UtilSettings.DEFAULT_DISTORTION_FACTOR
        assertTrue(helper.testPerformActionForHost(R.id.action_curvature_increase))
        assertEquals(1, finished.size)
        assertTrue("increase must raise the value", finished[0] > start)
        assertTrue(helper.testPerformActionForHost(R.id.action_curvature_decrease))
        assertEquals("a second step reports again, not swallowed by the pinch guard", 2, finished.size)
        assertTrue("decrease must lower it back", finished[1] < finished[0])
        assertNotNull(view.liveDistortionFactor)
    }

    @Test
    fun curvatureStopsAtTheLimitAndReportsNothingToDo() {
        repeat(40) { helper.testPerformActionForHost(R.id.action_curvature_increase) }
        assertFalse("already at the upper limit", helper.testPerformActionForHost(R.id.action_curvature_increase))
    }
}
