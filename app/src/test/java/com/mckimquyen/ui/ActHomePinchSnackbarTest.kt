package com.mckimquyen.ui

import android.os.Looper
import android.view.View
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.UtilSettings
import com.mckimquyen.views.LensView
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
@Config(sdk = [34], application = com.mckimquyen.app.RApplication::class)
class ActHomePinchSnackbarTest {

    private lateinit var settings: UtilSettings
    private lateinit var controller: ActivityController<ActHome>
    private lateinit var home: ActHome

    @Before
    fun setUp() {
        settings = UtilSettings(RuntimeEnvironment.getApplication())
        runBlocking { AppDatabase.getInstance().lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault()) }
        controller = Robolectric.buildActivity(ActHome::class.java).create().start().postCreate(null).visible()
        home = controller.get()
        settings.saveDistortionFactor(LENS_A, SAVED)
        settings.saveDistortionFactor(LENS_B, SAVED)
    }

    @After
    fun tearDown() {
        controller.stop().destroy()
        listOf(LENS_A, LENS_B).forEach(settings::deleteLensSettings)
    }

    private fun lensPage(id: String) = LensView(home).apply { lensId = id }

    private fun pinch(view: LensView, curvature: Float) {
        view.restoreLiveDistortionFactor(curvature)
        settings.savePendingDistortionFactor(view.lensId, curvature)
        home.showPinchCurvatureSnackbar(view.lensId, curvature)
        idle(SHORT_MS)
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun tapSave() {
        val snackbar = requireNotNull(home.pinchCurvatureSnackbar)
        snackbar.view.findViewById<View>(com.google.android.material.R.id.snackbar_action).performClick()
        idle(SHORT_MS)
    }

    @Test
    fun `a second pinch while the first message shows keeps the new curvature`() {
        val page = lensPage(LENS_A)
        home.setActiveLensView(page)

        pinch(page, FIRST)
        pinch(page, SECOND)

        assertEquals("the replaced message must not drop the new pinch", SECOND, page.liveDistortionFactor ?: 0f, DELTA)
        tapSave()
        assertEquals(SECOND, settings.getDistortionFactor(LENS_A), DELTA)
    }

    @Test
    fun `save after moving to another lens stores the curvature on the pinched lens`() {
        val pageA = lensPage(LENS_A)
        val pageB = lensPage(LENS_B)
        home.setActiveLensView(pageA)
        pinch(pageA, FIRST)

        home.setActiveLensView(pageB)
        tapSave()

        assertEquals(FIRST, settings.getDistortionFactor(LENS_A), DELTA)
        assertEquals("the lens on screen must stay as it was", SAVED, settings.getDistortionFactor(LENS_B), DELTA)
        assertNull(settings.getPendingDistortionFactor(LENS_A))
        assertNull(pageA.liveDistortionFactor)
    }

    @Test
    fun `an ignored message resets the pinched lens even after moving to another one`() {
        val pageA = lensPage(LENS_A)
        home.setActiveLensView(pageA)
        pinch(pageA, FIRST)

        home.setActiveLensView(lensPage(LENS_B))
        idle(TIMEOUT_MS)

        assertNull(pageA.liveDistortionFactor)
        assertNull(settings.getPendingDistortionFactor(LENS_A))
        assertEquals(SAVED, settings.getDistortionFactor(LENS_A), DELTA)
    }

    @Test
    fun `a pinch on another lens still resolves the earlier one`() {
        val pageA = lensPage(LENS_A)
        val pageB = lensPage(LENS_B)
        home.setActiveLensView(pageA)
        pinch(pageA, FIRST)
        home.setActiveLensView(pageB)
        pinch(pageB, SECOND)

        assertNull("lens A was never saved", pageA.liveDistortionFactor)
        assertEquals(SECOND, pageB.liveDistortionFactor ?: 0f, DELTA)
    }

    @Test
    fun `a page reused for another lens drops the unsaved curvature`() {
        val page = lensPage(LENS_A)
        page.restoreLiveDistortionFactor(FIRST)

        page.lensId = LENS_B

        assertNull(page.liveDistortionFactor)
    }

    private companion object {
        const val LENS_A = "pinch-a"
        const val LENS_B = "pinch-b"
        const val SAVED = 2.5f
        const val FIRST = 3.1f
        const val SECOND = 3.9f
        const val DELTA = 0.001f
        const val SHORT_MS = 600L
        const val TIMEOUT_MS = 5_000L
    }
}
