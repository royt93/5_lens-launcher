package com.mckimquyen.app

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mckimquyen.ui.ActSettings
import com.roy.sdkadbmob.AdManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Under the test runner (and benchmark builds) the SDK is configured but never started: screens still read
 * AdManager and must not crash, and no provider may exist so no ad can be requested.
 */
@RunWith(AndroidJUnit4::class)
class AdSdkConfiguredWithoutStartIntegrationTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    @Test
    fun theApplicationConfiguredTheSdkWithoutStartingIt() {
        assertTrue("setConfig must have run so screens can read SDK state", runCatching { AdManager.adConfig }.isSuccess)
        assertTrue(
            "no provider may exist under test, so the SDK reports no registered test devices and can request no ad",
            AdManager.getTestDeviceIds().isEmpty()
        )
    }

    @Test
    fun theConsentOverlayIsGoneAtOnceBecauseNoConsentFlowCanFinishWithoutAStartedSdk() {
        assertFalse(com.mckimquyen.util.AdSdkInitializer.isStarted())
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity {
                val overlay = it.findViewById<android.view.View>(com.mckimquyen.R.id.flAdOpenApp)
                assertTrue("overlay must not wait for a consent flow that cannot finish", overlay.visibility != android.view.View.VISIBLE)
            }
        }
    }

    @Test
    fun settingsOpensInAProcessWhereOnlyTheConfigExists() {
        ActivityScenario.launch(ActSettings::class.java).use { scenario ->
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }
}
