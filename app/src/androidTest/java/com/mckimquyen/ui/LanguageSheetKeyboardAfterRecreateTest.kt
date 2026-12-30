package com.mckimquyen.ui

import android.widget.EditText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.R
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Android 17 no longer restores the soft keyboard after a recreate the app does not handle. On the S24U the language sheet's search field lost
 * focus and the keyboard after a night-mode recreate, so the sheet has to ask for both again when it was focused before.
 */
@RunWith(AndroidJUnit4::class)
class LanguageSheetKeyboardAfterRecreateTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private companion object {
        const val SETTLE_MS = 1200L
        const val QUERY = "viet"
        const val SHEET_TAG = "LanguageBottomSheet"
    }

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun settle() { instrumentation.waitForIdleSync(); Thread.sleep(SETTLE_MS); instrumentation.waitForIdleSync() }

    private fun sheetOf(activity: ActSettings): LanguageBottomSheetDialogFragment? =
        activity.supportFragmentManager.fragments.filterIsInstance<LanguageBottomSheetDialogFragment>().firstOrNull()

    private fun imeVisible(field: EditText): Boolean =
        ViewCompat.getRootWindowInsets(field)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    @Test fun theKeyboardAndFocusComeBackAfterRecreate() {
        // On a cleared app the Terms dialog opens over the sheet again after the recreate and takes the keyboard with it.
        UtilSettings(instrumentation.targetContext).save(UtilSettings.KEY_READ_POLICY, true)
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            settle()
            scenario.onActivity { activity ->
                if (sheetOf(activity) == null) LanguageBottomSheetDialogFragment().show(activity.supportFragmentManager, SHEET_TAG)
            }
            settle()
            scenario.onActivity { activity ->
                val field = sheetOf(activity)!!.requireView().findViewById<EditText>(R.id.etSearch)
                field.requestFocus()
                field.setText(QUERY)
                androidx.core.view.WindowCompat.getInsetsController(sheetOf(activity)!!.dialog!!.window!!, field).show(WindowInsetsCompat.Type.ime())
            }
            settle()
            var before: android.app.Activity? = null
            scenario.onActivity { activity ->
                before = activity
                val field = sheetOf(activity)!!.requireView().findViewById<EditText>(R.id.etSearch)
                assertTrue("positive control: the field has focus before recreate", field.hasFocus())
                assertTrue("positive control: the keyboard is visible before recreate", imeVisible(field))
            }

            scenario.recreate()
            settle()

            scenario.onActivity { activity ->
                assertNotSame("positive control: the Activity really was recreated", before, activity)
                val sheet = sheetOf(activity)
                assertNotNull("positive control: the sheet was restored", sheet)
                val field = sheet!!.requireView().findViewById<EditText>(R.id.etSearch)
                assertEquals("the typed text survives", QUERY, field.text.toString())
                assertTrue("the field has focus again", field.hasFocus())
                assertTrue("the keyboard is visible again", imeVisible(field))
            }
        }
    }
}
