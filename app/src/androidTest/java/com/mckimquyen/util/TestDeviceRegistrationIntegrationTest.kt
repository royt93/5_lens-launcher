package com.mckimquyen.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.testing.VipTestConfig
import com.roy.sdkadbmob.AdManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Invalid traffic is the owner's worst risk, so this proves the real SDK ends up holding every owner test-device hash
 * (not just that our own list was parsed), and that no per-device or GAID value sneaks in.
 */
@RunWith(AndroidJUnit4::class)
class TestDeviceRegistrationIntegrationTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val hash = Regex("^[0-9A-F]{32}$")

    @Test
    fun theSdkHoldsEveryConfiguredOwnerHashAfterRegistration() {
        VipTestConfig.install()
        TestDeviceHelper.configureTestDevices(context)

        val held = AdManager.getTestDeviceIds()
        val expected = TestDeviceHelper.OWNER_TEST_DEVICE_IDS
        assertTrue("SDK is missing: ${expected - held.toSet()}", held.containsAll(expected))
    }

    @Test
    fun registrationIsIdempotent() {
        VipTestConfig.install()
        TestDeviceHelper.configureTestDevices(context)
        val first = AdManager.getTestDeviceIds()
        TestDeviceHelper.configureTestDevices(context)
        assertEquals(first, AdManager.getTestDeviceIds())
    }

    @Test
    fun noGaidAndNoRunningDeviceHashIsRegistered() {
        VipTestConfig.install()
        TestDeviceHelper.configureTestDevices(context)

        val androidId = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID).orEmpty()
        val runningHash = java.security.MessageDigest.getInstance("MD5").digest(androidId.toByteArray()).joinToString("") { "%02X".format(it) }
        val ownerHashes = TestDeviceHelper.OWNER_TEST_DEVICE_IDS.toSet()
        if (runningHash !in ownerHashes) {
            assertFalse("the running device must not register itself", runningHash in AdManager.getTestDeviceIds())
        }
        AdManager.getTestDeviceIds()
            .filter { !it.equals(com.google.android.gms.ads.AdRequest.DEVICE_ID_EMULATOR, ignoreCase = true) && it !in ownerHashes }
            .forEach { assertTrue("unexpected non-hash test id: $it", hash.matches(it)) }
    }

    @Test
    fun theReleaseBuildConfigCarriesAtLeastTheMeasuredDevices() {
        val configured = TestDeviceHelper.parseHashes(com.mckimquyen.BuildConfig.ADMOB_TEST_DEVICE_IDS)
        listOf("20652D1A736729EFA7405DA093EBBED0", "2F02DC1E95F4CEF9B3AC8A88B449AFF7", "63D7CD4BF8E6804C6F73F3C97BE4BFB2")
            .forEach { assertTrue("missing measured release hash $it", it in configured) }
    }
}
