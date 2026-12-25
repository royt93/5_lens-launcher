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
import org.robolectric.annotation.Config

/** FISH-035 ring rotation: the host handshake (submit, commit, roll back) and the preview lifecycle, through the real view. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewRingCommitTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 6
        const val ICON_PX = 48
    }

    private lateinit var view: LensView
    private lateinit var parent: FrameLayout
    private val requests = ArrayList<RingRotationRequest>()
    private val baseOrder = (0 until APP_COUNT).map { "com.ring.t$it" }

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.ring.t$i", name = "T$i", label = "T $i", iconCacheKey = "ringt#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        parent = FrameLayout(activity)
        activity.setContentView(parent)
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
            onRingRotatedListener = OnRingRotatedListener { requests += it }
        }
        parent.addView(view, FrameLayout.LayoutParams(SIZE_PX, SIZE_PX))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SIZE_PX, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, SIZE_PX, SIZE_PX)
        view.draw(Canvas())
        assertEquals("positive control: the fixture starts in base order", baseOrder, shown())
    }

    private fun shown() = view.displayedApps.map { it.packageName }

    private fun rotated(steps: Int) = baseOrder.drop(steps) + baseOrder.take(steps)

    @Test
    fun oneStepShowsTheRotatedOrderAndAsksTheHostToStoreIt() {
        assertTrue(view.rotateAndCommit(1))
        assertEquals(rotated(1), shown())
        val request = requests.single()
        assertEquals(rotated(1), request.apps.map { it.packageName })
        assertEquals(view.lensId, request.lensId)
        assertEquals(request.token, view.ringPendingTokenForTest())
    }

    @Test
    fun aSecondRotationIsRefusedWhileTheFirstAwaitsTheHost() {
        assertTrue(view.rotateAndCommit(1))
        assertFalse(view.rotateAndCommit(1))
        assertEquals("only one request reached the host", 1, requests.size)
    }

    @Test
    fun aCommittedAnswerKeepsTheOrderAndFreesTheNextRotation() {
        view.rotateAndCommit(1)
        view.resolveRingCommit(requests.single().token, committed = true)
        assertEquals(rotated(1), shown())
        assertNull(view.ringPendingTokenForTest())
        assertTrue("positive control: a new rotation is possible", view.rotateAndCommit(1))
        assertEquals(rotated(2), shown())
    }

    @Test
    fun aFailedAnswerBringsTheOldOrderBack() {
        view.rotateAndCommit(1)
        view.resolveRingCommit(requests.single().token, committed = false)
        assertEquals(baseOrder, shown())
        assertNull(view.ringPendingTokenForTest())
    }

    @Test
    fun anUnknownTokenChangesNothing() {
        view.rotateAndCommit(1)
        val token = requests.single().token
        view.resolveRingCommit(token + 1, committed = false)
        assertEquals("a stale answer must not roll back", rotated(1), shown())
        assertEquals(token, view.ringPendingTokenForTest())
        view.resolveRingCommit(token, committed = false)
        assertEquals(baseOrder, shown())
    }

    @Test
    fun anAnswerWithNothingPendingIsIgnored() {
        view.resolveRingCommit(1L, committed = false)
        view.resolveRingCommit(1L, committed = true)
        assertEquals(baseOrder, shown())
    }

    @Test
    fun withoutAHostListenerNothingRotates() {
        view.onRingRotatedListener = null
        assertFalse(view.rotateAndCommit(1))
        assertEquals(baseOrder, shown())
    }

    @Test
    fun aFullTurnIsANoOpAndIsNotSent() {
        assertFalse(view.rotateAndCommit(APP_COUNT))
        assertTrue(requests.isEmpty())
        assertEquals(baseOrder, shown())
    }

    @Test
    fun fewerThanTwoAppsCannotRotate() {
        view.setApps(ArrayList(listOf(App(id = 0, packageName = "com.ring.solo", name = "S", label = "S", iconCacheKey = "ringt#0"))))
        assertFalse(view.rotateAndCommit(1))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun aPreviewIsShownThenRestoredWhenTheHomeScreenPauses() {
        view.startRingPreviewForTest(2)
        assertTrue(view.isRingRotatingForTest())
        assertEquals(rotated(2), shown())
        assertFalse("a preview in progress blocks a host rotation", view.rotateAndCommit(1))
        view.cancelRingRotationForPause()
        assertFalse(view.isRingRotatingForTest())
        assertEquals(baseOrder, shown())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun switchingLensDropsAPreviewAndTheRequestInFlight() {
        view.startRingPreviewForTest(1)
        view.lensId = "other"
        assertFalse(view.isRingRotatingForTest())
        view.setApps(ArrayList(baseOrder.mapIndexed { i, pkg ->
            App(id = i, packageName = pkg, name = "T$i", label = "T $i", iconCacheKey = "ringt#$i")
        }))
        assertTrue(view.rotateAndCommit(1))
        val token = requests.single().token
        view.lensId = "third"
        assertNull("the pending request belongs to the old lens", view.ringPendingTokenForTest())
        view.resolveRingCommit(token, committed = true)
        assertNotNull(view.displayedApps)
    }

    @Test
    fun favouritesRotateAmongThemselvesAndStayAheadOfTheRest() {
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(
                id = i, packageName = "com.ring.t$i", name = "T$i", label = "T $i", iconCacheKey = "ringt#$i",
                isFavorite = i < 3
            )
        })
        view.setApps(apps)
        assertTrue(view.rotateAndCommit(1))
        assertEquals(
            listOf("com.ring.t1", "com.ring.t2", "com.ring.t0", "com.ring.t4", "com.ring.t5", "com.ring.t3"),
            shown()
        )
    }
}
