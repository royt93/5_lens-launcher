package com.mckimquyen.ui

import android.view.View
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.R
import com.mckimquyen.app.RApplication
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.enums.LauncherMode
import com.mckimquyen.model.App
import com.mckimquyen.services.AppEventManager
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI-029: toggling Clean Lens in Settings refreshes Home when it resumes. */
@RunWith(AndroidJUnit4::class)
class ActHomeCleanLensLiveUpdateWidgetTest {
    @get:Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val settings get() = UtilSettings(context)
    private val onlyApp = App(label = "Single App", packageName = "com.test.clean.mode", name = "Main")

    @Before
    fun setUp() {
        (context.applicationContext as RApplication).appRefreshPipeline.cancel()
        settings.setLauncherMode(LauncherMode.FISHEYE)
        settings.save(UtilSettings.KEY_SHOW_SEARCH_BAR, true)
        settings.save(UtilSettings.KEY_CLEAN_LENS_MODE, false)
        RAppsSingleton.instance.apps = arrayListOf(onlyApp)
    }

    private fun awaitSearchBar(scenario: ActivityScenario<ActHome>, expected: Int) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        var actual = View.INVISIBLE
        while (System.currentTimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { actual = it.findViewById<View>(R.id.searchBar).visibility }
            if (actual == expected) return
            Thread.sleep(POLL_MS)
        }
        assertEquals("Home search bar did not update after Settings event", expected, actual)
    }

    @Test
    fun cleanLensChangesInSettingsRefreshHomeAfterResume() {
        ActivityScenario.launch(ActHome::class.java).use { home ->
            awaitSearchBar(home, View.VISIBLE)
            launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { settingsScenario ->
                settingsScenario.onFragment { fragment ->
                    fragment.requireView().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swCleanLensMode).isChecked = true
                }
            }
            awaitSearchBar(home, View.GONE)

            launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { settingsScenario ->
                settingsScenario.onFragment { fragment ->
                    fragment.requireView().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swCleanLensMode).isChecked = false
                }
            }
            awaitSearchBar(home, View.VISIBLE)
        }
    }

    private fun pagerTopMargin(scenario: ActivityScenario<ActHome>): Int {
        var margin = -1
        scenario.onActivity {
            margin = (it.findViewById<View>(R.id.lensPager).layoutParams as android.view.ViewGroup.MarginLayoutParams).topMargin
        }
        return margin
    }

    private fun awaitPagerTopMargin(scenario: ActivityScenario<ActHome>, accept: (Int) -> Boolean, message: String) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        var actual = -1
        while (System.currentTimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            actual = pagerTopMargin(scenario)
            if (accept(actual)) return
            Thread.sleep(POLL_MS)
        }
        assertTrue("$message, last top margin: $actual", false)
    }

    @Test
    fun hidingTheSearchBarReleasesItsReservedTopSpaceAndShowingRestoresIt() {
        ActivityScenario.launch(ActHome::class.java).use { home ->
            awaitSearchBar(home, View.VISIBLE)
            val withBar = pagerTopMargin(home)
            launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { settingsScenario ->
                settingsScenario.onFragment { fragment ->
                    fragment.requireView().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swShowSearchBar).isChecked = false
                }
            }
            awaitSearchBar(home, View.GONE)
            awaitPagerTopMargin(home, { it < withBar }, "hiding the bar must shrink the lens column's top margin below $withBar")

            launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { settingsScenario ->
                settingsScenario.onFragment { fragment ->
                    fragment.requireView().findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swShowSearchBar).isChecked = true
                }
            }
            awaitSearchBar(home, View.VISIBLE)
            awaitPagerTopMargin(home, { it >= withBar }, "showing the bar again must restore a top margin of at least $withBar")
        }
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val POLL_MS = 50L
    }
}
