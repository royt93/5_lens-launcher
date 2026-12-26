package com.mckimquyen.views

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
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

/** A tap on an icon starts that app's real launcher intent, with no test launcher seam in between. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewLaunchIntentTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
        const val STEP_MS = 16L
        const val SETTLE_MS = 1_500L
        const val SETTLE_STEP_MS = 100L
    }

    private lateinit var view: LensView

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.launch.t$i", name = "com.launch.t$i.Main", label = "T $i", iconCacheKey = "launcht#$i")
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

    private fun iconNearestCentre(): Pair<Int, Rect> {
        var best = -1
        var bestDistance = Float.MAX_VALUE
        val bestRect = Rect()
        val candidate = Rect()
        for (i in 0 until APP_COUNT) {
            if (!view.getAppBounds(i, candidate)) continue
            val d = Math.hypot(
                (candidate.exactCenterX() - view.width / 2f).toDouble(),
                (candidate.exactCenterY() - view.height / 2f).toDouble()
            ).toFloat()
            if (d < bestDistance) { bestDistance = d; best = i; bestRect.set(candidate) }
        }
        assertTrue("positive control: a cell has bounds", best >= 0)
        return best to bestRect
    }

    private fun tap(bounds: Rect) {
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        send(down, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY())
        settle()
    }

    @Test
    fun aTapStartsTheTappedAppsLauncherComponentInANewTask() {
        val (index, bounds) = iconNearestCentre()
        val expected = view.displayedApps[index]
        tap(bounds)
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull("positive control: an activity was started", started)
        assertEquals(expected.packageName.toString(), started.component?.packageName)
        assertEquals(expected.name.toString(), started.component?.className)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.categories.orEmpty().contains(Intent.CATEGORY_LAUNCHER))
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertNull("exactly one launch", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

    @Test
    fun withoutAPackageManagerATapLaunchesNothing() {
        view.setPackageManager(null)
        val (_, bounds) = iconNearestCentre()
        tap(bounds)
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }
}
