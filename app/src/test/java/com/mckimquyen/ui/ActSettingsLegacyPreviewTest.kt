package com.mckimquyen.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.room.Room
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LayoutBackupLens
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.LensLockStore
import com.mckimquyen.util.LensUnlockAuthenticator
import com.mckimquyen.util.LensUnlockResult
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LayoutBackupEntry
import com.mckimquyen.model.PinnedZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ActSettingsLegacyPreviewTest {
    @Test
    fun `legacy preview finds installed apps before the singleton loads`() {
        val app = RuntimeEnvironment.getApplication()
        val component = "com.example.preview.Main"
        shadowOf(app.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = "com.example.preview"; name = component }
            }
        )
        val backup = LayoutBackup(LayoutBackup.SCHEMA_VERSION_V1, 0L, entries = listOf(
            LayoutBackupEntry("com.example.preview", component, 0, true, true, true, null, PinnedZone.NONE.name)
        ))
        RAppsSingleton.instance.clearAllData()
        Robolectric.buildActivity(ActSettings::class.java).setup().use { controller ->
            val activity = controller.get()
            activity.showLayoutImportPreview(backup)
            val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
            while (activity.layoutImportDialog == null && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(POLL_MS)
            }
            assertTrue("a real installed component must get a preview even before the scan", activity.layoutImportDialog?.isShowing == true)
        }
        RAppsSingleton.instance.clearAllData()
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (!done()) {
            assertTrue("timed out waiting for $what", System.nanoTime() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(POLL_MS)
        }
    }

    /** Confirms a v2 import that replaces a locked default lens and answers the unlock prompt with [answer]. */
    private fun importOverLockedLens(answer: LensUnlockResult?, keepsOpenLens: Boolean = true, check: (AppDatabase, () -> Int) -> Unit) = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }
        field.set(null, database)
        val locks = LensLockStore(app)
        database.lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault())
        locks.saveLocked(LensWorkspace.DEFAULT_LENS_ID, true)
        var requests = 0
        heldCallback = null
        try {
            Robolectric.buildActivity(ActSettings::class.java).setup().use { controller ->
                val activity = controller.get()
                activity.lensUnlockAuthenticatorForTest = object : LensUnlockAuthenticator {
                    override fun isAvailable(context: Context) = true
                    override fun authenticate(activity: AppCompatActivity, lensName: String, callback: (LensUnlockResult) -> Unit) {
                        requests++
                        promptedFor = lensName
                        // null: the system screen is still up, the test answers later.
                        if (answer == null) heldCallback = callback else callback(answer)
                    }
                }
                val lens = LayoutBackupLens(LensWorkspace.DEFAULT_LENS_ID, IMPORTED_NAME, 0, LensAppScope.ALL, emptySet(), false, emptyList())
                val open = LayoutBackupLens("open", "Open", 1, LensAppScope.ALL, emptySet(), false, emptyList())
                val lenses = if (keepsOpenLens) listOf(lens, open) else listOf(lens)
                activity.showLayoutImportPreview(LayoutBackup(2, 0L, lenses = lenses, activeLensId = LensWorkspace.DEFAULT_LENS_ID))
                shadowOf(Looper.getMainLooper()).idle()
                activity.layoutImportDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                if (keepsOpenLens) waitFor("the unlock prompt") { requests > 0 }
                if (answer == null) controller.pause().stop().destroy()
                check(database) { requests }
                assertTrue("the lock itself is never lifted by an import", locks.isLocked(LensWorkspace.DEFAULT_LENS_ID))
            }
        } finally {
            database.close()
            field.set(null, null)
            locks.delete(LensWorkspace.DEFAULT_LENS_ID)
        }
    }

    private var promptedFor: String? = null
    private var heldCallback: ((LensUnlockResult) -> Unit)? = null

    private fun defaultName(database: AppDatabase) =
        runBlocking { database.lensWorkspaceDao().findById(LensWorkspace.DEFAULT_LENS_ID)?.name }

    @Test
    fun `cancelling authentication leaves a locked import unwritten`() {
        importOverLockedLens(LensUnlockResult.CANCELLED) { database, _ ->
            Thread.sleep(LATE_WRITE_MS)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(LensWorkspace.DEFAULT_LENS_NAME, defaultName(database))
        }
    }

    @Test
    fun `an authentication error says the lens is locked and writes nothing`() {
        val locked = RuntimeEnvironment.getApplication().getString(R.string.lens_locked_message)
        importOverLockedLens(LensUnlockResult.ERROR) { database, _ ->
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(locked, ShadowToast.getTextOfLatestToast())
            assertEquals(LensWorkspace.DEFAULT_LENS_NAME, defaultName(database))
        }
    }

    @Test
    fun `an answer arriving after the screen is gone imports nothing`() {
        importOverLockedLens(null) { database, _ ->
            requireNotNull(heldCallback)(LensUnlockResult.SUCCESS)
            Thread.sleep(LATE_WRITE_MS)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(LensWorkspace.DEFAULT_LENS_NAME, defaultName(database))
        }
    }

    @Test
    fun `a file that would leave only locked lenses is refused without asking to unlock`() {
        val refused = RuntimeEnvironment.getApplication().getString(R.string.lens_lock_last_unlocked)
        importOverLockedLens(LensUnlockResult.SUCCESS, keepsOpenLens = false) { database, requests ->
            waitFor("the refusal") { ShadowToast.getTextOfLatestToast() == refused }
            assertEquals(0, requests())
            assertEquals(LensWorkspace.DEFAULT_LENS_NAME, defaultName(database))
        }
    }

    @Test
    fun `a successful authentication asks once and applies the whole import`() {
        val success = RuntimeEnvironment.getApplication().getString(R.string.layout_import_success)
        importOverLockedLens(LensUnlockResult.SUCCESS) { database, requests ->
            // The result message comes after the refresh: ending earlier leaves a posted LiveData event that blocks later tests.
            waitFor("the import result") { ShadowToast.getTextOfLatestToast() == success }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(IMPORTED_NAME, defaultName(database))
            assertEquals(1, requests())
            assertEquals("the prompt names the locked lens, not the action", LensWorkspace.DEFAULT_LENS_NAME, promptedFor)
        }
    }

    companion object {
        private const val WAIT_SECONDS = 5L
        private const val IMPORTED_NAME = "Imported"
        private const val POLL_MS = 10L
        private const val LATE_WRITE_MS = 500L
    }
}
