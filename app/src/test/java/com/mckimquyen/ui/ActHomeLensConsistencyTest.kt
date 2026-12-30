package com.mckimquyen.ui

import android.content.DialogInterface
import android.os.Looper
import com.mckimquyen.app.RApplication
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.ui.home.LensViewHolder
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.UtilSettings
import com.mckimquyen.views.LensView
import com.mckimquyen.views.RingRotationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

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

    private companion object {
        const val SECOND = "work"
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
