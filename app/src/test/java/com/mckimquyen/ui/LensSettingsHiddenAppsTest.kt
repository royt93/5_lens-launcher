package com.mckimquyen.ui

import android.app.Application
import android.content.DialogInterface
import android.content.Intent
import android.os.Looper
import android.view.View
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.UtilSettings
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [34], application = Application::class)
class LensSettingsHiddenAppsTest {

    private val settings get() = UtilSettings(RuntimeEnvironment.getApplication())
    private lateinit var controller: ActivityController<LensSettingsActivity>
    private val shown = App(label = "Shown", packageName = "com.test.shown", name = "Main")
    private val elsewhere = App(label = "Elsewhere", packageName = "com.test.elsewhere", name = "Main")
    private val hidden = App(label = "Hidden", packageName = "com.test.hidden", name = "Main")

    @Before
    fun setUp() {
        settings.deleteLensSettings(LENS)
        AppDatabase.init(RuntimeEnvironment.getApplication())
        runBlocking {
            AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace(LENS, "Work"))
            val dao = AppDatabase.getInstance().appPersistentDao()
            dao.insert(AppPersistent.defaults("com.test.hidden", "Main", LENS).copy(orderNumber = 0, appVisible = false))
            dao.insert(AppPersistent.defaults("com.test.shown", "Main", LENS).copy(orderNumber = 1))
        }
        RAppsSingleton.instance.apps = arrayListOf(shown, hidden, elsewhere)
        settings.saveLensAppScope(LENS, LensAppScope.SELECTED)
        settings.saveLensAppSelection(LENS, setOf(shown.identifier, hidden.identifier))
        controller = Robolectric.buildActivity(
            LensSettingsActivity::class.java, Intent().putExtra(LensSettingsActivity.EXTRA_LENS_ID, LENS)
        ).setup()
        waitFor("the screen to load") { button(R.id.btLensSettingsFreeze).isEnabled }
    }

    @After
    fun tearDown() {
        controller.pause().stop().destroy()
        settings.deleteLensSettings(LENS)
        RAppsSingleton.instance.clearAllData()
    }

    private fun button(id: Int): View = controller.get().findViewById(id)

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
        assertTrue("timed out waiting for $what", condition())
    }

    @Test
    fun `confirming the app picker unchanged keeps a hidden member of the lens`() {
        button(R.id.btLensSettingsApps).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        requireNotNull(controller.get().dialogForTest).getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        repeat(SETTLE_POLLS) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_MS)
        }

        assertEquals(setOf(shown.identifier, hidden.identifier), settings.getLensAppSelection(LENS))
    }

    @Test
    fun `freezing positions gives a hidden app its own place`() {
        button(R.id.btLensSettingsFreeze).performClick()
        waitFor("the lens to freeze") { settings.isLensFrozen(LENS) }

        val order = runBlocking { AppDatabase.getInstance().appPersistentDao().getAllForLens(LENS) }
            .associate { it.identifier to it.orderNumber }
        assertEquals(mapOf(hidden.identifier to 0, shown.identifier to 1), order)
    }

    private companion object {
        const val LENS = "hidden-apps-lens"
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
        const val SETTLE_POLLS = 50
    }
}
