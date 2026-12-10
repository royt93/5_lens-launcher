package com.mckimquyen.util

import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.ads.AdRequest
import com.mckimquyen.BuildConfig
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class TestDeviceHelperTest {
    private val gaid = "adaa42e7-9cc6-4a8a-9c90-d4d87842b12c"
    private val hashA = "20652D1A736729EFA7405DA093EBBED0"
    private val hashB = "E165942547A491D06E43E24870B990B2"

    private fun md5Upper(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray()).joinToString("") { "%02X".format(it) }

    @Test
    fun parseHashesKeepsOnlyValidAdMobHashesUppercasedAndDeduplicated() {
        val parsed = TestDeviceHelper.parseHashes("${hashA.lowercase()}, $hashB;$hashA\n$gaid, short, ")
        assertEquals(listOf(hashA, hashB), parsed)
    }

    @Test
    fun gaidIsNeverAcceptedAsAnAdMobTestDevice() {
        assertTrue(TestDeviceHelper.parseHashes(gaid).isEmpty())
    }

    @Test
    fun emptyOrGarbageConfigurationYieldsNoHashes() {
        assertTrue(TestDeviceHelper.parseHashes("").isEmpty())
        assertTrue(TestDeviceHelper.parseHashes(" , ; \n").isEmpty())
    }

    @Test
    fun ownerListComesFromBuildConfigAndIncludesTheEmulator() {
        val configured = TestDeviceHelper.parseHashes(BuildConfig.ADMOB_TEST_DEVICE_IDS)
        assertTrue(
            "ADMOB_TEST_DEVICE_IDS is empty: a build with no test devices would serve real ads to the owner's phones",
            configured.isNotEmpty()
        )
        assertTrue(TestDeviceHelper.OWNER_TEST_DEVICE_IDS.containsAll(configured))
        assertTrue(TestDeviceHelper.OWNER_TEST_DEVICE_IDS.contains(AdRequest.DEVICE_ID_EMULATOR))
    }

    @Test
    fun everyConfiguredIdIsAWellFormedHashOrTheEmulatorConstant() {
        TestDeviceHelper.OWNER_TEST_DEVICE_IDS
            .filter { it != AdRequest.DEVICE_ID_EMULATOR }
            .forEach { assertTrue("malformed test device id: $it", Regex("^[0-9A-F]{32}$").matches(it)) }
    }

    @Test
    fun theDeviceRunningTheAppIsNeverRegisteredAutomatically() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val strangerAndroidId = "0123456789abcdef"
        val strangerHash = md5Upper(strangerAndroidId)
        assertFalse(
            "fixture must not collide with an owner device, or this test proves nothing",
            TestDeviceHelper.OWNER_TEST_DEVICE_IDS.contains(strangerHash)
        )
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, strangerAndroidId)

        TestDeviceHelper.configureTestDevices(context)

        assertFalse(
            "registering the running device would turn every real user into a test device",
            TestDeviceHelper.OWNER_TEST_DEVICE_IDS.contains(strangerHash)
        )
        assertFalse(TestDeviceHelper.isConfiguredAsTestDevice(strangerHash))
    }

    @Test
    fun isConfiguredAsTestDeviceIsCaseInsensitiveAndRejectsBlank() {
        val first = TestDeviceHelper.OWNER_TEST_DEVICE_IDS.first { it != AdRequest.DEVICE_ID_EMULATOR }
        assertTrue(TestDeviceHelper.isConfiguredAsTestDevice(first.lowercase()))
        assertFalse(TestDeviceHelper.isConfiguredAsTestDevice(""))
    }
}
