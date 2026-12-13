package com.mckimquyen.feature.vip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.BuildConfig
import com.roy.sdkadbmob.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class VipLegacyEntitlementTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SDK_PREFS_FILE, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun seedLegacyVip(untilMs: Long) {
        context.getSharedPreferences(SDK_PREFS_FILE, Context.MODE_PRIVATE)
            .edit().putLong(KEY_VIP_UNTIL, untilMs).commit()
    }

    private fun newPreferences(): AppPreferences =
        AppPreferences::class.java.getDeclaredConstructor(Context::class.java)
            .apply { isAccessible = true }
            .newInstance(context)

    @Test
    fun unsignedLegacyVipIsHonoredBeforeSdkInit() {
        seedLegacyVip(FUTURE_UNTIL_MS)
        assertEquals(FUTURE_UNTIL_MS, newPreferences().getVipByKeyUntil())
    }

    @Test
    fun unsignedLegacyVipIsHonoredAfterIntegritySecretSet() {
        seedLegacyVip(FUTURE_UNTIL_MS)
        val prefs = newPreferences()
        prefs.setIntegritySecret(BuildConfig.VIP_KEY_SECRET)
        assertEquals(FUTURE_UNTIL_MS, prefs.getVipByKeyUntil())
    }

    @Test
    fun legacyVipSurvivesSecondReadAfterResigning() {
        seedLegacyVip(FUTURE_UNTIL_MS)
        val prefs = newPreferences()
        prefs.setIntegritySecret(BuildConfig.VIP_KEY_SECRET)
        prefs.getVipByKeyUntil()
        assertEquals(FUTURE_UNTIL_MS, newPreferences().apply {
            setIntegritySecret(BuildConfig.VIP_KEY_SECRET)
        }.getVipByKeyUntil())
    }

    @Test
    fun tamperedValueAfterResigningIsRejected() {
        seedLegacyVip(FUTURE_UNTIL_MS)
        val prefs = newPreferences()
        prefs.setIntegritySecret(BuildConfig.VIP_KEY_SECRET)
        prefs.getVipByKeyUntil()
        seedLegacyVip(FUTURE_UNTIL_MS + TAMPER_DELTA_MS)
        val reread = newPreferences().apply { setIntegritySecret(BuildConfig.VIP_KEY_SECRET) }
        assertEquals(0L, reread.getVipByKeyUntil())
    }

    @Test
    fun changingSecretAfterResigningDropsVip() {
        seedLegacyVip(FUTURE_UNTIL_MS)
        val prefs = newPreferences()
        prefs.setIntegritySecret(BuildConfig.VIP_KEY_SECRET)
        prefs.getVipByKeyUntil()
        val rotated = newPreferences().apply { setIntegritySecret(ROTATED_SECRET) }
        assertEquals(0L, rotated.getVipByKeyUntil())
    }

    private companion object {
        const val ROTATED_SECRET = "rotated-secret-for-test-only-0123456789"
        const val TAMPER_DELTA_MS = 86_400_000L
        const val SDK_PREFS_FILE = "loitp_admob"
        const val KEY_VIP_UNTIL = "keyVipByKeyUntil"
        const val FUTURE_UNTIL_MS = 4_102_444_800_000L
    }
}
