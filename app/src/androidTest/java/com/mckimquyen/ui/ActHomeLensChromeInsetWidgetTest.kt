package com.mckimquyen.ui

import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The lens name and page dots are drawn edge to edge, so a three-button navigation bar must not cover them. */
@RunWith(AndroidJUnit4::class)
class ActHomeLensChromeInsetWidgetTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private companion object {
        const val THREE_BUTTON_NAV_BAR_DP = 48
        const val STATUS_BAR_TOP_PX = 80
        const val MAX_ATTEMPTS = 5
    }

    // The system re-dispatches the real insets at unpredictable moments and they replace the synthetic ones,
    // so an attempt that loses that race is repeated; a bar that is really not honoured fails every attempt.
    @Test
    fun nameAndDotsStayAboveATallNavigationBar() {
        ActivityScenario.launch(ActHome::class.java).use { scenario ->
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.waitForIdleSync()
            var failure = ""
            repeat(MAX_ATTEMPTS) {
                if (failure.isNotEmpty() || it == 0) {
                    failure = ""
                    var navBarPx = 0
                    scenario.onActivity { activity ->
                        navBarPx = (THREE_BUTTON_NAV_BAR_DP * activity.resources.displayMetrics.density).toInt()
                        val root = activity.findViewById<View>(R.id.rootLayout)
                        activity.findViewById<View>(R.id.tvLensName).visibility = View.VISIBLE
                        activity.findViewById<View>(R.id.lensPageIndicator).visibility = View.VISIBLE
                        val tall = WindowInsetsCompat.Builder()
                            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, STATUS_BAR_TOP_PX, 0, navBarPx))
                            .build()
                        ViewCompat.dispatchApplyWindowInsets(root, tall)
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        failure = listOf(R.id.tvLensName, R.id.lensPageIndicator).firstNotNullOfOrNull { id ->
                            val view = activity.findViewById<View>(id)
                            val gapBelow = (view.parent as View).height - view.bottom
                            if (gapBelow >= navBarPx) null
                            else "${activity.resources.getResourceEntryName(id)} sits $gapBelow px above the bottom, the navigation bar covers $navBarPx px"
                        } ?: ""
                    }
                }
            }
            assertTrue(failure, failure.isEmpty())
        }
    }
}
