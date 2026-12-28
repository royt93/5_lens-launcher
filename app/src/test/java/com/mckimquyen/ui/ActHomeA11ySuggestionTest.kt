package com.mckimquyen.ui

import android.content.Context
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.UtilSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.mckimquyen.app.RApplication::class)
class ActHomeA11ySuggestionTest {

    private fun homeWithTouchExploration(): ActHome {
        val application = RuntimeEnvironment.getApplication()
        val manager = application.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        runBlocking { AppDatabase.getInstance().lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault()) }
        return Robolectric.buildActivity(ActHome::class.java).create().start().postCreate(null).visible().get()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun `resuming again while the suggestion shows does not count as turning it down`() {
        val settings = UtilSettings(RuntimeEnvironment.getApplication())
        val home = homeWithTouchExploration()
        assertFalse("positive control: nothing dismissed yet", settings.isA11ySuggestionDismissed())

        home.checkA11ySuggestion()
        idle()
        home.checkA11ySuggestion()
        idle()

        assertFalse("a second resume must not dismiss the first suggestion", settings.isA11ySuggestionDismissed())
    }

    @Test
    fun `the suggestion is shown when a screen reader is on`() {
        val home = homeWithTouchExploration()

        home.checkA11ySuggestion()
        idle()

        val field = ActHome::class.java.getDeclaredField("a11ySuggestionSnackbar").apply { isAccessible = true }
        val snackbar = field.get(home) as com.google.android.material.snackbar.Snackbar
        assertTrue(snackbar.isShown)
    }
}
