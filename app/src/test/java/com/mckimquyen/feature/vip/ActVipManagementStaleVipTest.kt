package com.mckimquyen.feature.vip

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.R
import com.roy.sdkadbmob.AdManager
import com.roy.sdkadbmob.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActVipManagementStaleVipTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        setSdkVipUntil(0L)
        VipPrefs(context).apply {
            clearGrantedAtMs()
            clearVipDays()
        }
        setSdkAppPreferences(
            AppPreferences::class.java.getDeclaredConstructor(Context::class.java)
                .apply { isAccessible = true }
                .newInstance(context)
        )
    }

    @After
    fun tearDown() {
        clearSdkVipCache()
        setSdkAppPreferences(null)
    }

    // The SDK keeps its entitlement store in a static that is only filled by its own init, which unit tests never run.
    private fun setSdkAppPreferences(value: AppPreferences?) {
        AdManager::class.java.getDeclaredField("appPreferences").apply { isAccessible = true }.set(null, value)
    }

    private fun clearSdkVipCache() {
        AdManager::class.java.getDeclaredField("cachedVipStatus").apply { isAccessible = true }.set(null, null)
    }

    private fun setSdkVipUntil(untilMs: Long) {
        context.getSharedPreferences(SDK_PREFS_FILE, Context.MODE_PRIVATE).edit().putLong(KEY_VIP_UNTIL, untilMs).commit()
    }

    @Test
    fun `watch ad tap after VIP turned on while open refreshes the screen instead of showing an ad`() {
        val activity = Robolectric.buildActivity(ActVipManagement::class.java).setup().get()
        val button = activity.findViewById<View>(R.id.btnWatchAdVip)
        assertTrue(button.isEnabled)

        setSdkVipUntil(FUTURE_UNTIL_MS)
        clearSdkVipCache()
        button.performClick()

        assertFalse("button must reflect the VIP state read at tap time", button.isEnabled)
    }

    @Test
    fun `countdown end keeps granted date and days while the SDK still reports VIP`() {
        val activity = Robolectric.buildActivity(ActVipManagement::class.java).setup().get()
        val prefs = VipPrefs(context)
        prefs.saveGrantedAtMs(GRANTED_AT_MS)
        prefs.saveVipDays(3)
        setSdkVipUntil(FUTURE_UNTIL_MS)

        activity.onVipCountdownFinished()

        assertEquals(GRANTED_AT_MS, prefs.getGrantedAtMs())
        assertEquals(3, prefs.getVipDays())
    }

    @Test
    fun `countdown end clears granted date and days once the SDK reports no VIP`() {
        val activity = Robolectric.buildActivity(ActVipManagement::class.java).setup().get()
        val prefs = VipPrefs(context)
        prefs.saveGrantedAtMs(GRANTED_AT_MS)
        prefs.saveVipDays(3)

        activity.onVipCountdownFinished()

        assertTrue(prefs.getGrantedAtMs() <= 0L)
        assertEquals(0, prefs.getVipDays())
    }

    @Test
    fun `VIP that expires while the screen is open returns it to the free state`() {
        setSdkVipUntil(FUTURE_UNTIL_MS)
        clearSdkVipCache()
        val activity = Robolectric.buildActivity(ActVipManagement::class.java).setup().get()
        val button = activity.findViewById<View>(R.id.btnWatchAdVip)
        assertFalse("positive control: VIP is on when the screen opens", button.isEnabled)

        setSdkVipUntil(EXPIRED_UNTIL_MS)
        activity.onVipCountdownFinished()

        assertTrue("the watch-ad button must come back once VIP expired", button.isEnabled)
    }

    private companion object {
        const val SDK_PREFS_FILE = "loitp_admob"
        const val KEY_VIP_UNTIL = "keyVipByKeyUntil"
        const val FUTURE_UNTIL_MS = 4_102_444_800_000L
        const val EXPIRED_UNTIL_MS = 1_000L
        const val GRANTED_AT_MS = 1_700_000_000_000L
    }
}
