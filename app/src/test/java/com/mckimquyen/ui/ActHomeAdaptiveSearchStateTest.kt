package com.mckimquyen.ui

import android.content.res.Configuration
import android.os.Looper
import com.google.android.material.search.SearchView
import com.mckimquyen.R
import com.mckimquyen.app.RApplication
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = RApplication::class, qualifiers = "w411dp-h891dp")
class ActHomeAdaptiveSearchStateTest {
    private companion object {
        const val QUERY = "Camera state"
        const val PHONE_WIDTH_DP = 411
        const val PHONE_HEIGHT_DP = 891
        const val LARGE_WIDTH_DP = 840
        const val LARGE_HEIGHT_DP = 600
    }

    private fun home(): ActivityController<ActHome> {
        runBlocking {
            AppDatabase.getInstance().lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault())
        }
        return Robolectric.buildActivity(ActHome::class.java).setup().visible()
    }

    private fun openSearch(activity: ActHome): SearchView {
        activity.openSearchFromHome()
        shadowOf(Looper.getMainLooper()).idle()
        val search = activity.findViewById<SearchView>(R.id.searchView)
        search.editText.setText(QUERY)
        assertEquals("Control: search is open", SearchView.TransitionState.SHOWN, search.currentTransitionState)
        assertEquals(QUERY, search.editText.text.toString())
        return search
    }

    private fun resize(controller: ActivityController<ActHome>, widthDp: Int, heightDp: Int) {
        val config = Configuration(controller.get().resources.configuration).apply {
            screenWidthDp = widthDp
            screenHeightDp = heightDp
            smallestScreenWidthDp = minOf(widthDp, heightDp)
            orientation = if (widthDp > heightDp) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
        }
        controller.configurationChange(config)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Control: new width applied", widthDp, controller.get().resources.configuration.screenWidthDp)
        assertEquals("Control: new height applied", heightDp, controller.get().resources.configuration.screenHeightDp)
    }

    private fun assertSearchPreserved(activity: ActHome) {
        val search = activity.findViewById<SearchView>(R.id.searchView)
        assertEquals("Query survives configuration change", QUERY, search.editText.text.toString())
        assertEquals("Search stays open", SearchView.TransitionState.SHOWN, search.currentTransitionState)
    }

    @Test
    fun searchSurvivesGrowingToALargeLandscapeWindowAndShrinkingBack() {
        val controller = home()
        try {
            val before = controller.get()
            openSearch(before)
            resize(controller, LARGE_WIDTH_DP, LARGE_HEIGHT_DP)
            assertSame("Manifest handles this configuration change", before, controller.get())
            assertSearchPreserved(controller.get())
            resize(controller, PHONE_WIDTH_DP, PHONE_HEIGHT_DP)
            assertSearchPreserved(controller.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun searchSurvivesAnExplicitActivityRecreation() {
        val controller = home()
        try {
            val before = controller.get()
            openSearch(before)
            controller.recreate()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotSame("Control: activity really recreated", before, controller.get())
            assertSearchPreserved(controller.get())
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
