package com.mckimquyen.util

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.room.Room
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LayoutBackupEntry
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.PinnedZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class WorkspaceLegacyImportTest {
    private var database: AppDatabase? = null
    private val app get() = RuntimeEnvironment.getApplication()
    private val backup = LayoutBackup(LayoutBackup.SCHEMA_VERSION_V1, 0L, entries = listOf(
        LayoutBackupEntry(PACKAGE, COMPONENT, 0, false, true, true, null, PinnedZone.START.name)
    ))

    @Before
    fun setUp() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        database = db
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, db)
        db.lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault())
        RAppsSingleton.instance.clearAllData()
    }

    @After
    fun tearDown() {
        RAppsSingleton.instance.clearAllData()
        database?.close()
        database = null
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    private fun installComponent() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        shadowOf(app.packageManager).addResolveInfoForIntent(intent, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = PACKAGE; name = COMPONENT }
        })
    }

    @Test
    fun `installed component is imported before the app snapshot is loaded`() = runBlocking {
        installComponent()

        WorkspaceBackupRoomStore(app, null).applyLegacyV1(LayoutImportApplier.planV1(backup))

        val row = requireNotNull(requireNotNull(database).appPersistentDao().findByIdentifier(AppPersistent.generateIdentifier(PACKAGE, COMPONENT)))
        assertTrue(row.isFavorite)
        assertFalse(row.appVisible)
        assertEquals(PinnedZone.START.name, row.pinnedZone)
    }

    @Test
    fun `stale cache cannot import an uninstalled component`() = runBlocking {
        RAppsSingleton.instance.apps = arrayListOf(App(packageName = PACKAGE, name = COMPONENT))

        WorkspaceBackupRoomStore(app, null).applyLegacyV1(LayoutImportApplier.planV1(backup))

        assertNull(requireNotNull(database).appPersistentDao().findByIdentifier(AppPersistent.generateIdentifier(PACKAGE, COMPONENT)))
    }

    @Test
    fun `legacy import cannot write into a locked default lens without authentication`() = runBlocking {
        installComponent()
        LensLockStore(app).saveLocked(LensWorkspace.DEFAULT_LENS_ID, true)
        val room = WorkspaceBackupRoomStore(app, null)
        val guarded = object : WorkspaceBackupImportStore by room {
            override suspend fun refreshWorkspace() = Unit
        }

        val result = WorkspaceBackupImportCoordinator(guarded).apply(backup)

        assertTrue("a locked lens must reject an unauthenticated write", result is WorkspaceBackupImportResult.Failed)
        assertNull(requireNotNull(database).appPersistentDao().findByIdentifier(AppPersistent.generateIdentifier(PACKAGE, COMPONENT)))
        assertTrue(LensLockStore(app).isLocked(LensWorkspace.DEFAULT_LENS_ID))
    }

    companion object {
        private const val PACKAGE = "com.example.legacy"
        private const val COMPONENT = "com.example.legacy.Main"
    }
}
