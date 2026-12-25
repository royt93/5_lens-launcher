package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** FISH-029 pin and unpin, and the guards of the direct launch path, driven through the real view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewFocusLockLaunchTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 12
        const val ICON_PX = 48
        const val PIN_X = 300f
        const val PIN_Y = 420f
    }

    private lateinit var activity: Activity
    private lateinit var parent: FrameLayout
    private lateinit var view: LensView

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.focus.t$i", name = "T$i", label = "T $i", iconCacheKey = "focust#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        parent = FrameLayout(activity)
        activity.setContentView(parent)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
        }
        parent.addView(view, FrameLayout.LayoutParams(SIZE_PX, SIZE_PX))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, SIZE_PX, SIZE_PX)
        view.draw(Canvas())
        assertTrue("positive control: the view is attached and sized", view.isAttachedToWindow && view.width > 0)
    }

    @Test
    fun aTapOnEmptySpacePinsTheFocusThereAndASecondOneReleasesIt() {
        assertFalse(view.isFocusPinnedForTest())
        assertTrue(view.toggleFocusLockAt(PIN_X, PIN_Y))
        assertEquals(PIN_X to PIN_Y, view.pinnedFocusForTest())
        assertTrue(view.toggleFocusLockAt(10f, 10f))
        assertFalse("the second toggle releases, wherever it lands", view.isFocusPinnedForTest())
        assertNull(view.pinnedFocusForTest())
    }

    @Test
    fun pointsOutsideTheViewOrNotFiniteNeverPin() {
        val bad = listOf(
            -1f to PIN_Y, PIN_X to -1f, view.width.toFloat() to PIN_Y, PIN_X to view.height.toFloat(),
            Float.NaN to PIN_Y, PIN_X to Float.POSITIVE_INFINITY
        )
        bad.forEach { (x, y) ->
            assertFalse("($x, $y) must be refused", view.toggleFocusLockAt(x, y))
            assertFalse(view.isFocusPinnedForTest())
        }
        assertTrue("positive control: a point inside still pins", view.toggleFocusLockAt(PIN_X, PIN_Y))
    }

    @Test
    fun aDetachedViewRefusesToPin() {
        parent.removeView(view)
        assertFalse(view.toggleFocusLockAt(PIN_X, PIN_Y))
        assertFalse(view.isFocusPinnedForTest())
    }

    @Test
    fun launchAppAtIndexStartsTheAppsComponentInItsOwnTask() {
        view.launchAppAtIndex(3)
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull("positive control: something was started", started)
        assertEquals("com.focus.t3", started.component?.packageName)
        assertEquals("T3", started.component?.className)
        assertTrue(started.flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun launchAppAtIndexIgnoresAnIndexOutsideTheListAndAViewWithoutPackageManager() {
        view.launchAppAtIndex(-1)
        view.launchAppAtIndex(APP_COUNT)
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
        view.setPackageManager(null)
        view.launchAppAtIndex(0)
        assertNull("no package manager, no launch", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

    @Test
    fun launchAppAtIndexWithNoAppsDoesNothing() {
        view.setApps(null)
        view.launchAppAtIndex(0)
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

}
