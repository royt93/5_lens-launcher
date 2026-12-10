package com.mckimquyen.util

import android.content.Context
import com.google.android.gms.ads.AdRequest
import com.mckimquyen.BuildConfig
import com.roy.sdkadbmob.AdManager

/**
 * Registers ONLY the owner's own devices as AdMob test devices, in every build type.
 * The SDK stores the list, merges its own QC hashes and applies it to MobileAds once the provider is ready,
 * so MobileAds must not be written here too.
 *
 * Never add the running device here: that turned every real user into a test device and served
 * them test ads. Hashes are per (device, signing certificate) MD5 of ANDROID_ID; a GAID is not
 * accepted by AdMob and is ignored silently, so it is filtered out.
 */
object TestDeviceHelper {
    private const val ADMOB_HASH_LENGTH = 32
    private val ADMOB_HASH = Regex("^[0-9A-F]{$ADMOB_HASH_LENGTH}$")

    fun parseHashes(raw: String): List<String> =
        raw.split(',', ';', ' ', '\n')
            .map { it.trim().uppercase() }
            .filter { ADMOB_HASH.matches(it) }
            .distinct()

    val OWNER_TEST_DEVICE_IDS: List<String> by lazy {
        parseHashes(BuildConfig.ADMOB_TEST_DEVICE_IDS) + AdRequest.DEVICE_ID_EMULATOR
    }

    @JvmStatic
    fun configureTestDevices(@Suppress("UNUSED_PARAMETER") context: Context) {
        val ids = OWNER_TEST_DEVICE_IDS
        AdManager.setTestDeviceIds(*ids.toTypedArray())
    }

    @JvmStatic
    fun isConfiguredAsTestDevice(deviceHash: String): Boolean =
        deviceHash.isNotEmpty() && OWNER_TEST_DEVICE_IDS.contains(deviceHash.uppercase())
}
