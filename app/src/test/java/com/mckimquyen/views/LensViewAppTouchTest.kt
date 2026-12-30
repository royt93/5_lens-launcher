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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * Host twin of the device test `LensViewCancelDoesNotLaunchIntegrationTest`: drives a real [LensView] with touch events and
 * observes the launch through [LensView.appLauncherForTest]. A cancelled pan must open nothing; a normal lift must open the
 * selected app (positive control, so "nothing launched" cannot pass because launching is broken).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewAppTouchTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
        const val DRAG_STEPS = 12
        const val DRAG_STEP_PX = 6f
        const val STEP_MS = 16L
        const val SETTLE_MS = 1_500L
        const val SETTLE_STEP_MS = 100L
        const val SLOW_PULL_STEPS = 60
    }

    private val launched = ArrayList<String>()
    private lateinit var view: LensView
    private lateinit var activity: Activity
    private lateinit var apps: ArrayList<App>

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.touch.t$i", name = "T$i", label = "T $i", iconCacheKey = "toucht#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            appLauncherForTest = { pkg, _ -> launched.add(pkg) }
            setApps(this@LensViewAppTouchTest.apps)
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
            measure(
                View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, SIZE_PX, SIZE_PX)
            draw(Canvas())
        }
        // The activity's own layout pass resizes the view to the window; let it happen now so every test sees one size.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_STEP_MS))
        view.draw(Canvas())
    }

    @After
    fun tearDown() {
        BitmapCache.clear()
    }

    private fun send(down: Long, action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
        view.draw(Canvas())
    }

    private fun settle() {
        var elapsed = 0L
        while (elapsed < SETTLE_MS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
            elapsed += STEP_MS
        }
    }

    private fun iconNearestCentre(): Rect {
        val best = Rect()
        var bestDistance = Float.MAX_VALUE
        val candidate = Rect()
        for (i in 0 until APP_COUNT) {
            if (!view.getAppBounds(i, candidate)) continue
            val d = Math.hypot(
                (candidate.exactCenterX() - view.width / 2f).toDouble(),
                (candidate.exactCenterY() - view.height / 2f).toDouble()
            ).toFloat()
            if (d < bestDistance) { bestDistance = d; best.set(candidate) }
        }
        assertTrue("positive control: a cell has bounds", bestDistance < Float.MAX_VALUE)
        return best
    }

    private fun panOutAndBackOntoAnIcon(): Triple<Long, Float, Float> {
        val bounds = iconNearestCentre()
        val down = SystemClock.uptimeMillis()
        val startX = bounds.exactCenterX()
        val startY = bounds.exactCenterY()
        send(down, MotionEvent.ACTION_DOWN, startX, startY)
        repeat(DRAG_STEPS) { step ->
            val offset = DRAG_STEP_PX * (step + 1)
            send(down, MotionEvent.ACTION_MOVE, startX + offset, startY + offset)
            ShadowSystemClock.advanceBy(Duration.ofMillis(STEP_MS))
        }
        repeat(DRAG_STEPS) { step ->
            val offset = DRAG_STEP_PX * (DRAG_STEPS - step - 1)
            send(down, MotionEvent.ACTION_MOVE, startX + offset, startY + offset)
            ShadowSystemClock.advanceBy(Duration.ofMillis(STEP_MS))
        }
        return Triple(down, startX, startY)
    }

    @Test
    fun aNormalLiftAfterAPanOpensTheSelectedApp() {
        val (down, x, y) = panOutAndBackOntoAnIcon()
        send(down, MotionEvent.ACTION_UP, x, y)
        settle()
        assertEquals("positive control: lifting after a pan opens exactly one app", 1, launched.size)
    }

    @Test
    fun aCancelledPanOpensNothing() {
        val (down, x, y) = panOutAndBackOntoAnIcon()
        send(down, MotionEvent.ACTION_CANCEL, x, y)
        settle()
        assertTrue("a cancelled gesture must not open an app (got $launched)", launched.isEmpty())
    }

    @Test
    fun aPlainTapOnAnIconOpensThatApp() {
        val bounds = iconNearestCentre()
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        send(down, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY())
        settle()
        assertEquals("a tap on an icon opens exactly one app", 1, launched.size)
    }

    @Test
    fun aTapOnEmptySpaceOpensNothing() {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, 1f, 1f)
        send(down, MotionEvent.ACTION_UP, 1f, 1f)
        settle()
        assertTrue("a tap on a gap must not open an app (got $launched)", launched.isEmpty())
    }

    @Test
    fun aLongPressOnAnIconDoesNotOpenItOnRelease() {
        val bounds = iconNearestCentre()
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + SETTLE_MS))
        val flag = LensView::class.java.getDeclaredField("mLongPressTriggered").apply { isAccessible = true }
        assertTrue("positive control: the long press fired before the release", flag.getBoolean(view))
        send(down, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY())
        settle()
        assertTrue("a long press opens the quick-action menu, not the app (got $launched)", launched.isEmpty())
    }

    private fun drag(fromX: Float, fromY: Float, dx: Float, dy: Float, steps: Int = 8) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, fromX, fromY)
        repeat(steps) { step ->
            val f = (step + 1) / steps.toFloat()
            send(down, MotionEvent.ACTION_MOVE, fromX + dx * f, fromY + dy * f)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
        }
        send(down, MotionEvent.ACTION_UP, fromX + dx, fromY + dy)
        settle()
    }

    @Test
    fun aPullDownFromTheTopFiresTheSearchListenerOnceAndOpensNoApp() {
        var searches = 0
        view.onSearchSwipeDownListener = OnSearchSwipeDownListener { searches++ }
        drag(fromX = view.width / 2f, fromY = 10f, dx = 0f, dy = 300f)
        assertEquals("one pull, one search", 1, searches)
        assertTrue("a search pull must not launch an app (got $launched)", launched.isEmpty())
    }

    @Test
    fun aSearchPullAfterAnEarlierLaunchDoesNotReopenThatApp() {
        val (down, x, y) = panOutAndBackOntoAnIcon()
        send(down, MotionEvent.ACTION_UP, x, y)
        settle()
        assertEquals("positive control: the first release opens one app", 1, launched.size)

        var searches = 0
        view.onSearchSwipeDownListener = OnSearchSwipeDownListener { searches++ }
        drag(fromX = view.width / 2f, fromY = 10f, dx = 0f, dy = 300f, steps = SLOW_PULL_STEPS)

        assertEquals("positive control: the pull opened search", 1, searches)
        assertEquals("the pull must not reopen the earlier app (got $launched)", 1, launched.size)
    }

    @Test
    fun aListChangeDuringTheHideAnimationStillOpensTheReleasedApp() {
        val (down, x, y) = panOutAndBackOntoAnIcon()
        val selected = LensView::class.java.getDeclaredField("mSelectIndex").apply { isAccessible = true }.getInt(view)
        assertTrue("positive control: an icon is selected", selected >= 0)
        send(down, MotionEvent.ACTION_UP, x, y)
        view.setApps(ArrayList(listOf(App(id = 99, packageName = "com.touch.new", name = "New", label = "New")) + apps))
        settle()
        assertEquals(listOf("com.touch.t$selected"), launched)
    }

    @Test
    fun aPullDownFromTheMiddleDoesNotOpenSearch() {
        var searches = 0
        view.onSearchSwipeDownListener = OnSearchSwipeDownListener { searches++ }
        drag(fromX = view.width / 2f, fromY = view.height / 2f, dx = 0f, dy = 300f)
        assertEquals("search is only reachable from the top slice", 0, searches)
    }

    @Test
    fun swipesFromTheTwoEdgesSwitchLensInOppositeDirections() {
        val seen = ArrayList<com.mckimquyen.gesture.EdgeSwipeDirection>()
        view.onEdgeSwipeListener = OnEdgeSwipeListener { seen += it }
        drag(fromX = 2f, fromY = view.height / 2f, dx = 300f, dy = 0f)
        drag(fromX = view.width - 2f, fromY = view.height / 2f, dx = -300f, dy = 0f)
        assertEquals("one switch per edge swipe, got $seen", 2, seen.size)
        assertTrue(seen.none { it == com.mckimquyen.gesture.EdgeSwipeDirection.NONE })
        assertTrue("the two edges must not give the same direction: $seen", seen[0] != seen[1])
        assertTrue("an edge swipe must not launch an app (got $launched)", launched.isEmpty())
    }

    @Test
    fun aSwipeFromTheRightEdgeAloneGoesToTheNextLens() {
        val seen = ArrayList<com.mckimquyen.gesture.EdgeSwipeDirection>()
        view.onEdgeSwipeListener = OnEdgeSwipeListener { seen += it }
        drag(fromX = view.width - 2f, fromY = view.height / 2f, dx = -300f, dy = 0f)
        assertEquals(listOf(com.mckimquyen.gesture.EdgeSwipeDirection.NEXT), seen)
    }

    @Test
    fun aSidewaysDragInTheMiddleIsLeftToThePagerAndSwitchesNothing() {
        val seen = ArrayList<com.mckimquyen.gesture.EdgeSwipeDirection>()
        view.onEdgeSwipeListener = OnEdgeSwipeListener { seen += it }
        drag(fromX = view.width / 2f, fromY = view.height / 2f, dx = 300f, dy = 0f)
        assertTrue("only a swipe that starts at an edge switches lens: $seen", seen.isEmpty())
    }
}
