package com.mckimquyen.ui

import android.view.View
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The privacy-options row exists but stays hidden unless UMP reports REQUIRED. Under the test runner the ad SDK is never configured, so
 * it must be hidden and Settings must still open: an unconfigured SDK may not crash this screen.
 */
@RunWith(AndroidJUnit4::class)
class FrmSettingsPrivacyOptionsWidgetTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    @Test
    fun rowAndDividerExistAndAreHiddenWhenConsentOptionsAreNotRequired() {
        launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { scenario ->
            scenario.onFragment { fragment ->
                val row = fragment.requireView().findViewById<View>(R.id.llPrivacyOptions)
                val divider = fragment.requireView().findViewById<View>(R.id.dividerPrivacyOptions)
                assertNotNull(row)
                assertNotNull(divider)
                assertEquals(View.GONE, row.visibility)
                assertEquals(View.GONE, divider.visibility)
            }
        }
    }

    @Test
    fun recreatingTheFragmentKeepsTheRowHiddenAndDoesNotCrash() {
        launchFragmentInContainer<FrmSettings>(themeResId = R.style.AppTheme_NoActionBar).use { scenario ->
            scenario.recreate()
            scenario.onFragment { fragment ->
                assertEquals(View.GONE, fragment.requireView().findViewById<View>(R.id.llPrivacyOptions).visibility)
            }
        }
    }
}
