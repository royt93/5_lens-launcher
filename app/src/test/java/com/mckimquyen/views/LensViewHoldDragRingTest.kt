package com.mckimquyen.views

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.search.QuickShortcut
import com.mckimquyen.util.BitmapCache
import org.junit.After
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Hold an icon, then either drag it to another lens or slide onto a ring chip, through the real touch path. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewHoldDragRingTest {
    private companion object {
        const val SIZE_PX = 1_000
        const val APP_COUNT = 12
        const val ICON_PX = 48
        const val DRAG_MOVE_PX = 60f
        const val RING_WAIT_MS = 3_000L
        const val POLL_MS = 10L
        const val IDLE_STEP_MS = 20L
        const val WORK_USER = 10
    }

    private lateinit var view: LensView
    private val dragsStarted = ArrayList<LensDragPayload>()
    private val dragsCancelled = ArrayList<Unit>()
    private val menusOpened = ArrayList<Int>()
    private val shortcutsRun = ArrayList<String>()
    private lateinit var heldCentre: Pair<Float, Float>
    private var downTime = 0L

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        val apps = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.hold.t$i", name = "T$i", label = "T $i", iconCacheKey = "holdt#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        apps.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(apps)
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
        }
        // The activity's own layout pass resizes the view and drops the grid cache, so let it finish before measuring.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(IDLE_STEP_MS))
        view.apply {
            draw(Canvas())
            appOptionsOpener = { index -> menusOpened += index; true }
            shortcutLauncherForTest = { _, shortcut, _ -> shortcutsRun += shortcut.id; true }
            onAppDragStartListener = object : OnAppDragStartListener {
                override fun onDragStarted(payload: LensDragPayload) { dragsStarted += payload }
                override fun onDragCancelled() { dragsCancelled += Unit }
            }
        }
        val bounds = Rect()
        assertTrue("positive control: a cell has bounds", view.getAppBounds(0, bounds))
        heldCentre = bounds.exactCenterX() to bounds.exactCenterY()
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun send(action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        view.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun holdTheIcon() {
        downTime = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, heldCentre.first, heldCentre.second)
        view.draw(Canvas())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 200L))
    }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + RING_WAIT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(IDLE_STEP_MS))
            view.draw(Canvas())
            if (condition()) return true
            Thread.sleep(POLL_MS)
        }
        return condition()
    }

    @Test
    fun movingAHeldIconOnceAnotherLensExistsStartsADragCarryingThatApp() {
        view.setHasOtherLenses(true)
        view.shortcutProviderForTest = { _, _ -> emptyList() }
        view.dragStarter = { _, clip, _, payload ->
            assertEquals("the clip carries the app identity", 1, clip.itemCount)
            payload is LensDragPayload
        }
        holdTheIcon()
        send(MotionEvent.ACTION_MOVE, heldCentre.first, heldCentre.second + DRAG_MOVE_PX)
        assertEquals(1, dragsStarted.size)
        assertEquals("com.hold.t0", dragsStarted[0].app.packageName.toString())
        send(MotionEvent.ACTION_MOVE, heldCentre.first, heldCentre.second + 2 * DRAG_MOVE_PX)
        assertEquals("a second move must not start a second drag", 1, dragsStarted.size)
        send(MotionEvent.ACTION_UP, heldCentre.first, heldCentre.second + 2 * DRAG_MOVE_PX)
        assertTrue("a drag that started opens no menu on release", menusOpened.isEmpty())
    }

    @Test
    fun replacingTheAppListDuringAHoldDoesNotDragWhateverNowSitsAtThatIndex() {
        view.setHasOtherLenses(true)
        view.shortcutProviderForTest = { _, _ -> emptyList() }
        view.dragStarter = { _, _, _, _ -> true }
        holdTheIcon()
        val replacement = ArrayList((0 until APP_COUNT).map { i ->
            App(id = i, packageName = "com.other.t$i", name = "O$i", label = "O $i", iconCacheKey = "holdo#$i")
        })
        val icon = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        replacement.forEach { RAppsSingleton.instance.setAppIcon(it.iconCacheKey, icon) }
        view.setApps(replacement)
        view.draw(Canvas())
        send(MotionEvent.ACTION_MOVE, heldCentre.first, heldCentre.second + DRAG_MOVE_PX)
        assertTrue("a drag must not start for an app the user never held (got ${dragsStarted.map { it.app.packageName }})", dragsStarted.isEmpty())
    }

    @Test
    fun whenTheSystemRefusesTheDragTheHoldFallsBackToTheMenu() {
        view.setHasOtherLenses(true)
        view.shortcutProviderForTest = { _, _ -> emptyList() }
        view.dragStarter = { _, _, _, _ -> false }
        holdTheIcon()
        send(MotionEvent.ACTION_MOVE, heldCentre.first, heldCentre.second + DRAG_MOVE_PX)
        assertEquals(1, dragsStarted.size)
        assertEquals("the host is told the drag did not happen", 1, dragsCancelled.size)
        assertEquals("the menu opens instead of doing nothing", listOf(0), menusOpened)
    }

    @Test
    fun withASingleLensAHeldIconNeverStartsADrag() {
        view.setHasOtherLenses(false)
        view.shortcutProviderForTest = { _, _ -> emptyList() }
        var asked = false
        view.dragStarter = { _, _, _, _ -> asked = true; true }
        holdTheIcon()
        send(MotionEvent.ACTION_MOVE, heldCentre.first, heldCentre.second + DRAG_MOVE_PX)
        assertFalse(asked)
        assertTrue(dragsStarted.isEmpty())
    }

    @Test
    fun holdingAnIconWithShortcutsRaisesTheRingAndSlidingOntoAChipRunsOnlyThatShortcut() {
        view.shortcutProviderForTest = { _, pkg ->
            listOf(QuickShortcut("a", pkg, "Label a", null), QuickShortcut("b", pkg, "Label b", null))
        }
        holdTheIcon()
        assertTrue("the ring appears", waitUntil { view.isFocusRingActiveForTest() })
        view.draw(Canvas())
        val slots = view.focusRingSlotsForTest()
        assertEquals(2, slots.size)
        assertTrue("the menu waits for release while the ring is up", menusOpened.isEmpty())
        val chip = slots[1].rect
        send(MotionEvent.ACTION_MOVE, chip.centerX(), chip.centerY())
        assertEquals("the chip under the finger is the active one", 1, view.activeFocusChipIndexForTest())
        send(MotionEvent.ACTION_UP, chip.centerX(), chip.centerY())
        assertEquals(listOf("b"), shortcutsRun)
        assertFalse("the ring is gone after release", view.isFocusRingActiveForTest())
    }

    @Test
    fun releasingAHeldIconOffEveryChipOpensTheAppMenuAndRunsNoShortcut() {
        view.shortcutProviderForTest = { _, pkg -> listOf(QuickShortcut("a", pkg, "Label a", null)) }
        holdTheIcon()
        assertTrue(waitUntil { view.isFocusRingActiveForTest() })
        assertNotNull(view.focusRingSlotsForTest().firstOrNull())
        send(MotionEvent.ACTION_UP, heldCentre.first, heldCentre.second)
        assertTrue(shortcutsRun.isEmpty())
        assertEquals(listOf(0), menusOpened)
    }

    private fun workFirstApps() = ArrayList((0 until APP_COUNT).map { i ->
        App(
            id = i, packageName = "com.hold.t$i", name = "T$i", label = "T $i", iconCacheKey = "holdt#$i",
            userId = if (i == 0) WORK_USER else 0
        )
    })

    @Test
    fun holdingAWorkProfileIconNeverAsksForShortcutsOfThePersonalApp() {
        var asked = 0
        view.shortcutProviderForTest = { _, pkg -> asked++; listOf(QuickShortcut("a", pkg, "Label a", null)) }
        view.setApps(workFirstApps())
        view.draw(Canvas())
        holdTheIcon()
        waitUntil { menusOpened.isNotEmpty() }
        assertEquals("the personal app's shortcuts must not be queried for a work row", 0, asked)
        assertFalse("no ring for a work row", view.isFocusRingActiveForTest())
        assertEquals("the app menu opens instead", listOf(0), menusOpened)
    }

    @Test
    fun holdingAPersonalIconStillRaisesTheRingWhenAWorkRowExists() {
        view.shortcutProviderForTest = { _, pkg -> listOf(QuickShortcut("a", pkg, "Label a", null)) }
        view.setApps(workFirstApps())
        view.draw(Canvas())
        val bounds = Rect()
        assertTrue("positive control: the second cell has bounds", view.getAppBounds(1, bounds))
        downTime = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY())
        view.draw(Canvas())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout() + 200L))
        assertTrue("the ring appears for a personal row", waitUntil { view.isFocusRingActiveForTest() })
    }
}
