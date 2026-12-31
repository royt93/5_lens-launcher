package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import com.mckimquyen.util.UtilSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** The hover name: shown over the held icon while the lens is panning, and only then. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewHoverLabelDrawTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
        const val STEP_MS = 16L
        const val SETTLE_STEP_MS = 100L
        const val DRAG_STEPS = 4
        const val DRAG_STEP_PX = 6f
    }

    private class TextCanvas : Canvas() {
        val texts = ArrayList<String>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { texts += text }
    }

    private lateinit var view: LensView
    private lateinit var settings: UtilSettings
    private val labels = (0 until APP_COUNT).map { "T $it" }.toSet()

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.hover.t$i", name = "T$i", label = "T $i", iconCacheKey = "hovert#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        settings = UtilSettings(activity)
        settings.save(UtilSettings.KEY_SHOW_NAME_APP_HOVER, true)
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

    private fun centreIcon(): Rect {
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

    @Test
    fun `a label with markup is drawn instead of crashing the launcher`() {
        view.setApps(ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.hover.t$i", name = "T$i", label = SpannableString("T $i"), iconCacheKey = "hovert#$i")
        }))
        view.draw(Canvas())
        holdOnTheCentreIcon(pan = true)
        val canvas = TextCanvas()

        view.draw(canvas)

        assertEquals("positive control: a label was drawn", 1, shownLabels(canvas).size)
    }

    private fun shownLabels(canvas: TextCanvas) = canvas.texts.filter { it in labels }

    /** Finger down on the centre icon; with [pan] it moves out past the touch slop and back onto the icon. Returns the last point. */
    private fun holdOnTheCentreIcon(pan: Boolean): Pair<Long, Pair<Float, Float>> {
        val b = centreIcon()
        val down = SystemClock.uptimeMillis()
        val x = b.exactCenterX()
        val y = b.exactCenterY()
        send(down, MotionEvent.ACTION_DOWN, x, y)
        if (pan) {
            repeat(DRAG_STEPS) { step ->
                send(down, MotionEvent.ACTION_MOVE, x, y + DRAG_STEP_PX * (step + 1))
                ShadowSystemClock.advanceBy(Duration.ofMillis(STEP_MS))
            }
            repeat(DRAG_STEPS) { step ->
                send(down, MotionEvent.ACTION_MOVE, x, y + DRAG_STEP_PX * (DRAG_STEPS - step - 1))
                ShadowSystemClock.advanceBy(Duration.ofMillis(STEP_MS))
            }
        }
        return down to (x to y)
    }

    private fun drawnNow() = TextCanvas().also {
        view.draw(it)
    }

    @Test
    fun whileTheLensPansItNamesTheIconUnderTheFinger() {
        holdOnTheCentreIcon(pan = true)
        val shown = shownLabels(drawnNow())
        assertTrue("an app name is drawn, got ${drawnNow().texts}", shown.isNotEmpty())
    }

    @Test
    fun beforeAnyPanNoNameIsDrawn() {
        holdOnTheCentreIcon(pan = false)
        assertTrue(shownLabels(drawnNow()).isEmpty())
    }

    @Test
    fun theNameFollowsItsSettingAndCleanLensMode() {
        holdOnTheCentreIcon(pan = true)
        assertFalse("positive control: shown while on", shownLabels(drawnNow()).isEmpty())
        settings.save(UtilSettings.KEY_SHOW_NAME_APP_HOVER, false)
        assertTrue("setting off", shownLabels(drawnNow()).isEmpty())
        settings.save(UtilSettings.KEY_SHOW_NAME_APP_HOVER, true)
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, true)
        assertTrue("clean lens hides it", shownLabels(drawnNow()).isEmpty())
    }

    @Test
    fun liftingTheFingerRemovesTheName() {
        val (down, point) = holdOnTheCentreIcon(pan = true)
        assertFalse("positive control", shownLabels(drawnNow()).isEmpty())
        send(down, MotionEvent.ACTION_CANCEL, point.first, point.second)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_500L))
        assertTrue(shownLabels(drawnNow()).isEmpty())
    }
}
