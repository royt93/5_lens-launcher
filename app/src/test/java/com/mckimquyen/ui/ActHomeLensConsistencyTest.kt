package com.mckimquyen.ui

import android.content.DialogInterface
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.mckimquyen.app.RApplication
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.ui.home.LensViewHolder
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.PolaroidExportHelper
import com.mckimquyen.util.UtilSettings
import com.mckimquyen.views.LensView
import com.mckimquyen.views.RingRotationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = RApplication::class)
class ActHomeLensConsistencyTest {

    private lateinit var settings: UtilSettings
    private lateinit var controller: ActivityController<ActHome>
    private lateinit var home: ActHome
    private val lens = LensWorkspace.createDefault()
    private val dao get() = AppDatabase.getInstance().lensWorkspaceDao()

    private val first = app("first", 0)
    private val hidden = app("hidden", 1, visible = false)
    private val last = app("last", 2)

    private fun app(label: String, order: Int, visible: Boolean = true) =
        App(label = label, packageName = "com.test.$label", name = "Main", orderNumber = order, isVisible = visible)

    @Before
    fun setUp() {
        val application = RuntimeEnvironment.getApplication() as RApplication
        application.appRefreshPipeline.cancel()
        settings = UtilSettings(application)
        settings.deleteLensSettings(lens.id)
        runBlocking {
            withContext(Dispatchers.IO) { AppDatabase.getInstance().clearAllTables() }
            dao.insertIfAbsent(lens)
            listOf(first, hidden, last).forEach {
                AppDatabase.getInstance().appPersistentDao().insert(
                    AppPersistent.defaults(it.packageName.toString(), "Main").copy(orderNumber = it.orderNumber, appVisible = it.isVisible)
                )
            }
        }
        RAppsSingleton.instance.apps = arrayListOf(first, hidden, last)
        controller = Robolectric.buildActivity(ActHome::class.java).create().start().postCreate(null).visible()
        home = controller.get()
        waitFor("the first lens list") { lensNames() == listOf(lens.name) }
    }

    @After
    fun tearDown() {
        controller.stop().destroy()
        settings.deleteLensSettings(lens.id)
        settings.deleteLensSettings(SECOND)
        settings.save(UtilSettings.KEY_ACTIVE_LENS_ID, lens.id)
        RAppsSingleton.instance.clearAllData()
    }

    private val holder: LensViewHolder
        get() = ActHome::class.java.getDeclaredField("lensHolder").apply { isAccessible = true }.get(home) as LensViewHolder

    private fun lensNames() = holder.currentLenses().map { it.name }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue("timed out waiting for $what", condition())
    }

    private fun page() = LensView(home).apply {
        lensId = lens.id
        setApps(arrayListOf(first, last))
    }

    private fun storedOrder() = runBlocking {
        AppPersistent.awaitPendingWrites()
        AppDatabase.getInstance().appPersistentDao().getAllForLens(lens.id).sortedBy { it.orderNumber }
            .map { it.identifier.substringAfter("com.test.").substringBefore("-") to it.orderNumber }
    }

    @Test
    fun `coming back to home shows lenses added, renamed and deleted elsewhere`() {
        controller.stop()
        runBlocking {
            dao.insertOrUpdate(LensWorkspace(SECOND, "Work", orderIndex = 1))
            dao.insertOrUpdate(lens.copy(name = "Renamed"))
        }
        controller.restart()
        waitFor("the added and renamed lenses") { lensNames() == listOf("Renamed", "Work") }
        assertEquals(2, holder.adapter().itemCount)

        controller.stop()
        runBlocking { dao.deleteLensIfMoreThanOne(SECOND) }
        controller.restart()
        waitFor("the deleted lens to go") { lensNames() == listOf("Renamed") }
        assertEquals(1, holder.adapter().itemCount)
    }

    private fun confirmChooseApps() {
        home.showLensAppsDialog(lens)
        shadowOf(Looper.getMainLooper()).idle()
        requireNotNull(home.lensDialog).getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `confirming the app picker unchanged keeps a hidden member of the lens`() {
        settings.saveLensAppScope(lens.id, LensAppScope.SELECTED)
        settings.saveLensAppSelection(lens.id, setOf(first.identifier, hidden.identifier))

        confirmChooseApps()

        assertEquals(setOf(first.identifier, hidden.identifier), settings.getLensAppSelection(lens.id))
    }

    @Test
    fun `confirming the app picker unchanged leaves the lens on its list`() {
        settings.saveLensAppScope(lens.id, LensAppScope.SELECTED)
        settings.saveLensAppSelection(lens.id, setOf(first.identifier, last.identifier))

        confirmChooseApps()

        assertEquals("nothing was changed", LensAppScope.SELECTED, settings.getLensAppScope(lens.id))
        assertEquals(setOf(first.identifier, last.identifier), settings.getLensAppSelection(lens.id))
    }

    @Test
    fun `confirming the app picker unchanged keeps a lens that shows everything`() {
        confirmChooseApps()

        assertEquals("apps installed later must still appear", LensAppScope.ALL, settings.getLensAppScope(lens.id))
    }

    @Test
    fun `freezing positions keeps a hidden app right behind the app it followed`() {
        home.setActiveLensView(page())

        home.onLensMenuItemSelected(ActHome.MENU_ID_FREEZE_LENS, 0)

        assertEquals(listOf("first" to 0, "hidden" to 1, "last" to 2), storedOrder())
    }

    @Test
    fun `freezing positions gives no number to an unshown app that never had one`() {
        val unnumbered = hidden.copyWithOrder(-1)
        RAppsSingleton.instance.apps = arrayListOf(first, unnumbered, last)
        runBlocking {
            AppDatabase.getInstance().appPersistentDao().setOrders(
                listOf(AppPersistent.defaults(hidden.packageName.toString(), "Main").copy(orderNumber = -1))
            )
        }
        home.setActiveLensView(page())

        home.onLensMenuItemSelected(ActHome.MENU_ID_FREEZE_LENS, 0)

        assertEquals(listOf("hidden" to -1, "first" to 0, "last" to 1), storedOrder())
    }

    @Test
    fun `rotating a ring keeps a hidden app right behind the app it followed`() {
        val view = page()
        holder.bindLensView(view, lens)

        requireNotNull(view.onRingRotatedListener).onRingRotated(RingRotationRequest(1L, lens.id, listOf(last, first)))
        waitFor("the ring order") { settings.isLensFrozen(lens.id) }

        assertEquals(listOf("last" to 0, "first" to 1, "hidden" to 2), storedOrder())
    }

    private fun secondLensWithItsOwnOrder() {
        controller.stop()
        runBlocking {
            dao.insertOrUpdate(LensWorkspace(SECOND, "Work", orderIndex = 1))
            val rows = AppDatabase.getInstance().appPersistentDao()
            rows.insert(AppPersistent.defaults(last.packageName.toString(), "Main", SECOND).copy(orderNumber = 0))
            rows.insert(AppPersistent.defaults(hidden.packageName.toString(), "Main", SECOND).copy(orderNumber = 1))
            rows.insert(AppPersistent.defaults(first.packageName.toString(), "Main", SECOND).copy(orderNumber = 2, appVisible = false))
        }
        controller.restart()
        waitFor("the second lens") { lensNames().size == 2 }
    }

    @Test
    fun `a shared sheet shows each lens with its own order and hidden apps`() {
        secondLensWithItsOwnOrder()
        home.setActiveLensView(page())
        var appsForLens: ((String) -> ArrayList<App>)? = null
        Mockito.mockStatic(PolaroidExportHelper::class.java) { call ->
            @Suppress("UNCHECKED_CAST")
            if (call.method.name == "exportContactSheetAsync") appsForLens = call.arguments[APPS_ARGUMENT] as (String) -> ArrayList<App>
            null
        }.use {
            home.exportActiveLensImage()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = requireNotNull(home.lensDialog)
            dialog.listView.performItemClick(null, 1, 1L)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            waitFor("the export to start") { appsForLens != null }
        }

        fun shared(lensId: String) = requireNotNull(appsForLens)(lensId).map { it.label.toString() }
        assertEquals(listOf("first", "last"), shared(lens.id))
        assertEquals("the second lens must not borrow the active lens's layout", listOf("last", "hidden"), shared(SECOND))
    }

    @Test
    fun `a page swiped away while the share loads is not drawn as the shared lens`() {
        secondLensWithItsOwnOrder()
        val view = page()
        home.setActiveLensView(view)
        var liveView: Any? = "not called"
        Mockito.mockStatic(PolaroidExportHelper::class.java) { call ->
            if (call.method.name == "exportContactSheetAsync") liveView = call.arguments[LIVE_VIEW_ARGUMENT]
            null
        }.use {
            home.exportActiveLensImage()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = requireNotNull(home.lensDialog)
            dialog.listView.performItemClick(null, 1, 1L)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            view.lensId = SECOND
            waitFor("the export to start") { liveView != "not called" }
        }

        assertEquals("a page that now shows another lens must not be captured", null, liveView)
    }

    @Test
    fun `the home list takes the landscape side padding after a rotation`() {
        val list = home.findViewById<View>(com.mckimquyen.R.id.rvHomeAppList)
        fun px(dp: Int) = Math.round(dp * home.resources.displayMetrics.density)

        rotateForTest("+w720dp-h360dp-land")
        home.onConfigurationChanged(home.resources.configuration)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(px(64), list.paddingLeft)
    }

    @Test
    fun `the grid ends above the lens name once a second lens exists`() {
        val pager = home.findViewById<View>(com.mckimquyen.R.id.lensPager)
        val label = home.findViewById<View>(com.mckimquyen.R.id.tvLensName)
        fun bottomMargin(view: View) = (view.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        assertEquals("a single lens keeps the full height", 0, bottomMargin(pager))

        runBlocking { dao.insertOrUpdate(LensWorkspace(SECOND, "Work", orderIndex = 1)) }
        holder.refreshLensList()
        waitFor("the second lens") { lensNames().size == 2 }
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(label.measuredHeight > 0)
        assertEquals(bottomMargin(label) + label.measuredHeight, bottomMargin(pager))
    }

    @Test
    fun `search results stay clear of a side navigation bar`() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(30, 0, 100, 0))
            .build()

        ViewCompat.dispatchApplyWindowInsets(home.findViewById(com.mckimquyen.R.id.rootLayout), insets)

        val content = home.findViewById<View>(com.mckimquyen.R.id.searchContent)
        assertEquals(30, content.paddingLeft)
        assertEquals(100, content.paddingRight)
    }

    @Test
    fun `the move target chooser closes with its page`() {
        secondLensWithItsOwnOrder()
        val view = page()
        val root = home.findViewById<android.view.ViewGroup>(com.mckimquyen.R.id.rootLayout)
        root.addView(view)
        LensView::class.java.getDeclaredMethod("chooseMoveTarget", App::class.java).apply { isAccessible = true }.invoke(view, first)
        waitFor("the chooser") { ShadowDialog.getLatestDialog()?.isShowing == true }
        val chooser = ShadowDialog.getLatestDialog()

        root.removeView(view)

        assertFalse(chooser.isShowing)
    }

    /** Starts home the way it starts after the process died with a pinch on the second lens still unanswered. */
    private fun restartWithPendingPinchOnSecondLens(): LensView {
        controller.stop().destroy()
        runBlocking { dao.insertOrUpdate(LensWorkspace(SECOND, "Work", orderIndex = 1)) }
        settings.saveDistortionFactor(SECOND, SAVED_CURVATURE)
        settings.savePendingDistortionFactor(SECOND, PINCHED_CURVATURE)
        settings.save(UtilSettings.KEY_ACTIVE_LENS_ID, SECOND)
        controller = Robolectric.buildActivity(ActHome::class.java).create().start().postCreate(null).visible()
        home = controller.get()
        waitFor("the second lens page") { holder.pager().currentItem == 1 && holder.lensViewAt(1)?.liveDistortionFactor != null }
        waitFor("the curvature message") { home.pinchCurvatureSnackbar?.isShown == true }
        return requireNotNull(holder.lensViewAt(1))
    }

    @Test
    fun `ignoring the curvature message after a process death undoes the pinch on screen`() {
        val page = restartWithPendingPinchOnSecondLens()
        assertEquals("positive control: the pinch was restored", PINCHED_CURVATURE, page.liveDistortionFactor ?: 0f, DELTA)

        requireNotNull(home.pinchCurvatureSnackbar).dismiss()
        waitFor("the message to go") { settings.getPendingDistortionFactor(SECOND) == null }

        assertNull("the discarded curvature must not stay on screen", page.liveDistortionFactor)
        assertEquals(SAVED_CURVATURE, settings.getDistortionFactor(SECOND), DELTA)
    }

    private companion object {
        const val APPS_ARGUMENT = 5
        const val LIVE_VIEW_ARGUMENT = 3
        const val SAVED_CURVATURE = 2.5f
        const val PINCHED_CURVATURE = 3.9f
        const val DELTA = 0.001f
        const val SECOND = "work"
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
