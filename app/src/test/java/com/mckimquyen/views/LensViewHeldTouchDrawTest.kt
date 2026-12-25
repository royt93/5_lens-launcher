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
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import com.mckimquyen.util.UtilSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * While a finger rests on the grid the draw path takes its busiest branches (depth of field, chromatic fringes, vignette).
 * Settings are written before the view is built because the show animation re-reads them when the touch starts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewHeldTouchDrawTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 40
        const val ICON_PX = 48
        const val SETTLE_MS = 2_000L
        const val STEP_MS = 16L
        const val MOVE_PX = 60f
    }

    private lateinit var view: LensView

    @After
    fun tearDown() = BitmapCache.clear()

    private fun holdFingerOnAnIcon(depthOfField: Boolean, chromatic: Boolean, vignette: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        BitmapCache.init(app)
        UtilSettings(app).apply {
            save(UtilSettings.KEY_DEPTH_OF_FIELD, depthOfField)
            save(UtilSettings.KEY_CHROMATIC_ABERRATION, chromatic)
            save(UtilSettings.KEY_LENS_VIGNETTE, vignette)
        }
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.held.t$i", name = "T$i", label = "T $i", iconCacheKey = "heldt#$i")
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
        val bounds = Rect()
        assertTrue("positive control: a cell has bounds", view.getAppBounds(0, bounds))
        val down = SystemClock.uptimeMillis()
        // The lens only "shows" once the finger has moved past the touch slop, and a sideways move is read as a page swipe, so move vertically.
        listOf(MotionEvent.ACTION_DOWN to 0f, MotionEvent.ACTION_MOVE to MOVE_PX).forEach { (action, offset) ->
            val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY() + offset, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        var elapsed = 0L
        while (elapsed < SETTLE_MS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
            view.draw(Canvas())
            elapsed += STEP_MS
        }
    }

    @Test
    fun withEveryEffectOffNothingIsBlurredOrFringed() {
        holdFingerOnAnIcon(depthOfField = false, chromatic = false, vignette = false)
        assertEquals(DepthOfField.Mode.OFF, view.dofLastMode)
        assertEquals(0, view.chromaIconsForTest)
    }

    @Test
    fun depthOfFieldFadesFarIconsWhenTheFingerRests() {
        holdFingerOnAnIcon(depthOfField = true, chromatic = false, vignette = false)
        assertEquals("a host canvas is software, so the fade fallback is used", DepthOfField.Mode.ALPHA, view.dofLastMode)
        assertTrue("icons were sorted into bands", view.dofBandCounts.sum() > 0)
        assertTrue("some icons fall outside the sharp band", view.dofBandCounts.drop(1).sum() > 0)
    }

    @Test
    fun chromaticFringesAreDrawnOnSomeIconsWhenTheFingerRests() {
        holdFingerOnAnIcon(depthOfField = false, chromatic = true, vignette = false)
        assertTrue("fringes on at least one icon, got ${view.chromaIconsForTest}", view.chromaIconsForTest > 0)
    }

    @Test
    fun allThreeEffectsTogetherStillDrawAndKeepTheirOwnSignals() {
        holdFingerOnAnIcon(depthOfField = true, chromatic = true, vignette = true)
        assertEquals(DepthOfField.Mode.ALPHA, view.dofLastMode)
        assertTrue(view.chromaIconsForTest > 0)
        assertTrue(view.dofBandCounts.sum() > 0)
    }
}
