package com.mckimquyen.util

import android.content.Context
import androidx.preference.PreferenceManager
import com.mckimquyen.feature.vip.VipPrefs
import com.mckimquyen.search.PermissionAskedFlags
import com.mckimquyen.search.SearchHistoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A restored or damaged preference file can hold another type under a key; these reads run at start-up and must fall back instead of crashing. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class SafePrefsWrongTypeTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        listOf("vip_screen_prefs", "app_search_history", "app_preferences").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun named(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun `positive control - the harness really stores a wrong type`() {
        val prefs = named("vip_screen_prefs")
        prefs.edit().putString("vip_days", "x").commit()
        assertThrows(ClassCastException::class.java) { prefs.getInt("vip_days", 0) }
    }

    @Test
    fun `helpers fall back to the given default on a wrong type`() {
        val prefs = named("helpers")
        prefs.edit().putString("a", "x").commit()
        assertEquals(7, prefs.safeGetInt("a", 7))
        assertEquals(7L, prefs.safeGetLong("a", 7L))
        assertTrue(prefs.safeGetBoolean("a", true))
        prefs.edit().putInt("b", 3).commit()
        assertEquals("d", prefs.safeGetString("b", "d"))
        assertEquals(3, prefs.safeGetInt("b", 0))
    }

    @Test
    fun `language reads fall back instead of throwing`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putInt("Locale.Helper.Language.Selected", 1).putInt("Locale.Helper.Selected.Language", 1).commit()

        assertFalse(LocaleHelper.isLanguageSelected(context))
        assertTrue(LocaleHelper.getLanguage(context).isNotEmpty())
    }

    @Test
    fun `vip prefs read the missing key value on a wrong type`() {
        val vip = VipPrefs(context)
        named("vip_screen_prefs").edit()
            .putString("granted_at_ms", "x").putString("pref_user_redeemed_key_at_least_once", "x").putString("vip_days", "x")
            .commit()

        assertEquals(0L, vip.getGrantedAtMs())
        assertFalse(vip.userRedeemedAtLeastOnce())
        assertEquals(0, vip.getVipDays())
    }

    @Test
    fun `search history ignores wrong typed lists`() {
        named("app_search_history").edit().putInt("recent_component_keys", 1).putInt("recent_component_times", 1).commit()

        assertEquals(emptyList<String>(), SearchHistoryStore(context).recentKeys())
    }

    @Test
    fun `a wrong typed device marker means not asked`() {
        named("app_preferences").edit().putString("asked_here_${UtilSettings.KEY_FLASHLIGHT_PERMISSION_REQUESTED}", "x").commit()
        UtilSettings(context).save(UtilSettings.KEY_FLASHLIGHT_PERMISSION_REQUESTED, true)

        assertFalse(PermissionAskedFlags.isAsked(context, UtilSettings.KEY_FLASHLIGHT_PERMISSION_REQUESTED))
    }
}
