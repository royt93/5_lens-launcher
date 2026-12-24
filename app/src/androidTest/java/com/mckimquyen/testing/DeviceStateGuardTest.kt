package com.mckimquyen.testing

import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** TEST-005: the guard restores added, changed and removed keys, the app list, and it does so after a failing test. */
@RunWith(AndroidJUnit4::class)
class DeviceStateGuardTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    init { com.mckimquyen.model.AppDatabase.init(InstrumentationRegistry.getInstrumentation().targetContext) }

    private val sentinelAdded = "t005_added_key"
    private val sentinelChanged = "t005_changed_key"
    private val sentinelRemoved = "t005_removed_key"

    /** Runs [body] under a fresh guard, the way a test class would, and always runs the guard's cleanup. */
    private fun underGuard(body: () -> Unit) {
        val guard = DeviceStateGuard()
        guard.apply(object : org.junit.runners.model.Statement() {
            override fun evaluate() = body()
        }, org.junit.runner.Description.createTestDescription(javaClass, "x")).evaluate()
    }

    @Test
    fun addedChangedAndRemovedKeysAreAllRestored_andAbsentStaysAbsent() {
        check(prefs.edit().putString(sentinelChanged, "before").putBoolean(sentinelRemoved, true).commit())
        try {
            underGuard {
                prefs.edit().putString(sentinelAdded, "x").putString(sentinelChanged, "after").remove(sentinelRemoved).commit()
            }
            assertFalse("a key the test added must be removed again", prefs.contains(sentinelAdded))
            assertEquals("a changed key must get its old value back", "before", prefs.getString(sentinelChanged, null))
            assertEquals("a removed key must come back", true, prefs.getBoolean(sentinelRemoved, false))
        } finally {
            prefs.edit().remove(sentinelAdded).remove(sentinelChanged).remove(sentinelRemoved).commit()
        }
    }

    @Test
    fun theAppListIsRestored() {
        val original = RAppsSingleton.instance.apps
        try {
            underGuard { RAppsSingleton.instance.apps = arrayListOf(App(label = "t005", packageName = "t005.pkg", name = "T005")) }
            assertEquals(original?.map { it.packageName }, RAppsSingleton.instance.apps?.map { it.packageName })
        } finally {
            RAppsSingleton.instance.apps = original
        }
    }

    @Test
    fun stateIsRestoredEvenWhenTheTestBodyFails() {
        try {
            val expected = AssertionError("simulated test failure")
            try {
                underGuard {
                    prefs.edit().putString(sentinelAdded, "leak").commit()
                    throw expected
                }
                org.junit.Assert.fail("the test failure must propagate")
            } catch (actual: AssertionError) {
                org.junit.Assert.assertSame(expected, actual)
            }
            assertFalse("cleanup must run after a failing test", prefs.contains(sentinelAdded))
        } finally {
            prefs.edit().remove(sentinelAdded).commit()
        }
    }

    @Test
    fun animationScaleInTheGlobalNamespaceIsRestored() {
        val key = android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
        val resolver = context.contentResolver
        val original = android.provider.Settings.Global.getString(resolver, key)
        try {
            underGuard { shell("settings put global $key 0.37") }
            assertEquals(original, android.provider.Settings.Global.getString(resolver, key))
        } finally {
            shell(if (original == null) "settings delete global $key" else "settings put global $key $original")
        }
    }

    @Test
    fun appSeesRestoredFontScaleImmediatelyAfterGuardCleanup() {
        val key = android.provider.Settings.System.FONT_SCALE
        val original = android.provider.Settings.System.getString(context.contentResolver, key)
        val expected = original?.toFloatOrNull() ?: 1.0f
        try {
            underGuard { shell("settings put system $key 2.0") }
            assertEquals(expected, context.resources.configuration.fontScale, 0f)
        } finally {
            shell(if (original == null) "settings delete system $key" else "settings put system $key $original")
        }
    }

    /** I18N-001: a test that changes the per-app locale must not leak it to the next class. */
    @Test
    fun appLocalesAreRestoredAfterATestChangesThem() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 33)
        AppLocaleProbe.assertRestored(context, ::underGuard)
    }

    private fun shell(command: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ).use { it.readBytes() }
    }

    /**
     * 21 device classes delete lenses with `dao.delete(lens)`, which (no ON DELETE CASCADE) leaves that
     * lens's app rows behind. Orphans then break the next class's `replaceWorkspace` require().
     */
    @Test
    fun appRowsOfALensDeletedByTheTestAreRemovedToo() {
        val db = com.mckimquyen.model.AppDatabase.getInstance()
        val lensId = "t005-orphan-lens"
        try {
            underGuard {
                kotlinx.coroutines.runBlocking {
                    db.lensWorkspaceDao().insertOrUpdate(com.mckimquyen.model.LensWorkspace(lensId, "T005", 9))
                    db.appPersistentDao().insert(com.mckimquyen.model.AppPersistent(
                        packageName = "t005.pkg", name = "T005", identifier = "t005.pkg-T005", lensId = lensId))
                    // exactly what the leaking classes do: drop the lens, forget its rows
                    db.lensWorkspaceDao().getAll().filter { it.id == lensId }.forEach { db.lensWorkspaceDao().delete(it) }
                }
            }
            val orphans = kotlinx.coroutines.runBlocking {
                val ids = db.lensWorkspaceDao().getAll().map { it.id }.toSet()
                db.appPersistentDao().getAllRows().filter { it.lensId !in ids }
            }
            assertEquals("no app row may point at a lens that no longer exists", emptyList<String>(), orphans.map { it.identifier })
        } finally {
            kotlinx.coroutines.runBlocking { db.appPersistentDao().deleteForLens(lensId) }
        }
    }

    @Test
    fun dedicatedLensAccessPreferencesAreRestored() {
        val lockPrefs = context.getSharedPreferences("lens_access_prefs", android.content.Context.MODE_PRIVATE)
        val original = lockPrefs.all.toMap()
        try {
            underGuard {
                lockPrefs.edit().clear().putBoolean("lens_locked_t005", true).commit()
            }
            assertEquals("device-local lock prefs must be restored", original, lockPrefs.all)
        } finally {
            lockPrefs.edit().clear().apply {
                original.forEach { (key, value) ->
                    when (value) {
                        is String -> putString(key, value)
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    }
                }
            }.commit()
        }
    }

    @Test
    fun aSecondGuardAfterTheFirstSeesTheRestoredState() {
        check(prefs.edit().putString(sentinelChanged, "v1").commit())
        try {
            underGuard { prefs.edit().putString(sentinelChanged, "v2").commit() }
            underGuard { assertEquals("v1", prefs.getString(sentinelChanged, null)); prefs.edit().putString(sentinelChanged, "v3").commit() }
            assertEquals("v1", prefs.getString(sentinelChanged, null))
            assertTrue(prefs.contains(sentinelChanged))
        } finally {
            prefs.edit().remove(sentinelChanged).commit()
        }
    }
}

/**
 * Kept out of [DeviceStateGuardTest] so that class loads below API 33: a lambda capturing a
 * `LocaleManager` becomes a synthetic method of the test class, and the runner's reflection fails on it.
 */
private object AppLocaleProbe {
    @androidx.annotation.RequiresApi(33)
    fun assertRestored(context: android.content.Context, underGuard: (() -> Unit) -> Unit) {
        val manager = context.getSystemService(android.app.LocaleManager::class.java)
        val original = manager.applicationLocales
        try {
            underGuard { manager.applicationLocales = android.os.LocaleList.forLanguageTags("ja-JP") }
            org.junit.Assert.assertEquals(original, manager.applicationLocales)
        } finally {
            manager.applicationLocales = original
        }
    }
}
