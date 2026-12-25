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
import org.junit.Assert.assertNull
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

/** A ViewPager2 page is detached and attached again as the same instance: detach must free what it holds and attach must rebuild it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewDetachReattachTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
    }

    private lateinit var activity: Activity
    private lateinit var parent: FrameLayout
    private lateinit var view: LensView
    private val launched = ArrayList<String>()

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.detach.t$i", name = "T$i", label = "T $i", iconCacheKey = "detacht#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        parent = FrameLayout(activity)
        activity.setContentView(parent)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            appLauncherForTest = { pkg, _ -> launched.add(pkg) }
            setApps(apps)
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
        }
        parent.addView(view)
        layOutAndDraw()
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun layOutAndDraw() {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, SIZE_PX, SIZE_PX)
        view.draw(Canvas())
    }

    private fun send(down: Long, action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
        view.draw(Canvas())
    }

    private fun longPressFlag() = LensView::class.java.getDeclaredField("mLongPressTriggered")
        .apply { isAccessible = true }.getBoolean(view)

    @Test
    fun detachFreesTheGestureListenersAndTheAccessibilityHelper() {
        view.onSearchSwipeDownListener = OnSearchSwipeDownListener { }
        view.onEdgeSwipeListener = OnEdgeSwipeListener { }
        view.onEmptySpaceLongPressListener = OnEmptySpaceLongPressListener { _, _ -> }
        view.onCurvatureAdjustedListener = OnCurvatureAdjustedListener { _, _ -> }
        assertNotNull("positive control: the helper is installed while attached", view.getAccessibilityHelper())
        parent.removeView(view)
        assertNull(view.onSearchSwipeDownListener)
        assertNull(view.onEdgeSwipeListener)
        assertNull(view.onEmptySpaceLongPressListener)
        assertNull(view.onCurvatureAdjustedListener)
        assertNull(view.getAccessibilityHelper())
    }

    private fun pressAnIconAndWaitPastTheLongPressTimeout(detachFirst: Boolean) {
        val bounds = Rect()
        assertTrue("positive control: a cell has bounds", view.getAppBounds(0, bounds))
        send(SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        if (detachFirst) parent.removeView(view)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 1_000L))
    }

    @Test
    fun aLongPressOnAnIconFiresWhenTheViewStaysAttached() {
        pressAnIconAndWaitPastTheLongPressTimeout(detachFirst = false)
        assertTrue("positive control: the timer really fires", longPressFlag())
    }

    @Test
    fun aPendingLongPressNeverFiresAfterDetach() {
        pressAnIconAndWaitPastTheLongPressTimeout(detachFirst = true)
        assertFalse("the long press timer must be cancelled by detach", longPressFlag())
    }

    @Test
    fun reattachingTheSameInstanceRestoresAccessibilityAndTheGrid() {
        parent.removeView(view)
        parent.addView(view)
        layOutAndDraw()
        assertNotNull("TalkBack nodes come back", view.getAccessibilityHelper())
        val bounds = Rect()
        assertTrue("the page is not blank after coming back", view.getAppBounds(0, bounds))
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        send(down, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_500L))
        assertEquals("a tap after reattach still opens an app", 1, launched.size)
    }
}
