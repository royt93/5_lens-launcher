package com.mckimquyen.util

import androidx.room.Room
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LayoutBackupLens
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.PinnedZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class WorkspaceCheckpointRecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private var database: AppDatabase? = null
    private val checkpoint = LayoutBackup(
        LayoutBackup.CURRENT_SCHEMA_VERSION, 0L,
        lenses = listOf(LayoutBackupLens(
            LensWorkspace.DEFAULT_LENS_ID, LensWorkspace.DEFAULT_LENS_NAME, 0,
            LensAppScope.ALL, emptySet(), false, emptyList()
        )), activeLensId = LensWorkspace.DEFAULT_LENS_ID
    )
    private val backups get() = LocalWorkspaceBackups(temp.root)

    @Before
    fun setUp() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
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

    private fun store(): WorkspaceBackupImportStore {
        val room = WorkspaceBackupRoomStore(RuntimeEnvironment.getApplication(), null)
        return object : WorkspaceBackupImportStore by room {
            override suspend fun refreshWorkspace() = Unit
        }
    }

    private fun markPending() {
        backups.markImportPending(requireNotNull(backups.save(checkpoint.toJson())))
    }

    @Test
    fun `startup recovery removes organization added by the interrupted import`() = runBlocking {
        val db = requireNotNull(database)
        markPending()
        val added = AppPersistent.defaults(PACKAGE, COMPONENT).copy(
            appVisible = false, isFavorite = true, folderName = "Imported", pinnedZone = PinnedZone.START.name,
            openCount = OPENS, notificationCount = BADGE, paletteColor = COLOR, appOpened = false
        )
        db.appPersistentDao().insert(added)

        assertTrue(WorkspaceImportRecovery.recoverPending(store(), backups))

        val row = requireNotNull(db.appPersistentDao().findByIdentifier(added.identifier))
        assertTrue("a row absent from the checkpoint must not keep the imported hidden flag", row.appVisible)
        assertFalse(row.isFavorite)
        assertNull(row.folderName)
        assertEquals(PinnedZone.NONE.name, row.pinnedZone)
        assertEquals(OPENS, row.openCount)
        assertEquals(BADGE, row.notificationCount)
        assertEquals(COLOR, row.paletteColor)
        assertFalse("recovery never unlocks an app", row.appOpened)
        assertFalse(WorkspaceImportRecovery.recoverPending(store(), backups))
    }

    @Test
    fun `startup recovery preserves work profile organization omitted by portable checkpoints`() = runBlocking {
        val db = requireNotNull(database)
        markPending()
        val work = AppPersistent.defaults(PACKAGE, COMPONENT, userId = WORK_USER_ID).copy(
            appVisible = false, isFavorite = true, folderName = "Work", pinnedZone = PinnedZone.END.name,
            openCount = OPENS
        )
        db.appPersistentDao().insert(work)
        RAppsSingleton.instance.apps = arrayListOf(com.mckimquyen.model.App(label = "Primary", packageName = PACKAGE, name = COMPONENT))

        assertTrue(WorkspaceImportRecovery.recoverPending(store(), backups))

        assertEquals(work.copy(id = null), requireNotNull(db.appPersistentDao().findByIdentifier(work.identifier)).copy(id = null))
    }

    @Test
    fun `fallback recovery also removes the new imported organization`() = runBlocking {
        val db = requireNotNull(database)
        val room = store()
        val failing = object : WorkspaceBackupImportStore by room {
            private var failPreferences = true
            override fun replacePreferences(plan: LayoutImportApplier.WorkspacePlan) {
                if (failPreferences) {
                    failPreferences = false
                    error("preference write failed")
                }
                room.replacePreferences(plan)
            }
            override suspend fun restoreDatabase(snapshot: Any) = error("rollback failed")
        }
        val entry = com.mckimquyen.model.LayoutBackupEntry(PACKAGE, COMPONENT, 0, false, true, true, "Imported", PinnedZone.START.name)
        val imported = LayoutBackup(
            LayoutBackup.CURRENT_SCHEMA_VERSION, 0L,
            lenses = listOf(checkpoint.lenses.single().copy(entries = listOf(entry))),
            activeLensId = LensWorkspace.DEFAULT_LENS_ID
        )

        val result = WorkspaceImportRecovery(failing, backups) { checkpoint.toJson() }.apply(imported)

        assertTrue(result is WorkspaceBackupImportResult.Recovered)
        val row = requireNotNull(db.appPersistentDao().findByIdentifier(AppPersistent.generateIdentifier(PACKAGE, COMPONENT)))
        assertTrue(row.appVisible)
        assertFalse(row.isFavorite)
        assertEquals(PinnedZone.NONE.name, row.pinnedZone)
        assertNull(backups.pendingCheckpoint())
    }

    @Test
    fun `v2 import cannot delete a locked lens without authentication`() = runBlocking {
        val db = requireNotNull(database)
        db.lensWorkspaceDao().insertIfAbsent(LensWorkspace("locked", "Locked", 1))
        LensLockStore(RuntimeEnvironment.getApplication()).saveLocked("locked", true)

        val result = WorkspaceBackupImportCoordinator(store()).apply(checkpoint)

        assertTrue(result is WorkspaceBackupImportResult.Failed)
        assertNotNull(db.lensWorkspaceDao().findById("locked"))
    }

    @Test
    fun `an import may not leave only locked lenses even after authentication`() = runBlocking {
        val db = requireNotNull(database)
        db.lensWorkspaceDao().insertIfAbsent(LensWorkspace("work", "Work", 1))
        val locks = LensLockStore(RuntimeEnvironment.getApplication())
        locks.saveLocked(LensWorkspace.DEFAULT_LENS_ID, true)
        val authenticated = WorkspaceBackupRoomStore(
            RuntimeEnvironment.getApplication(), null, authenticatedLensIds = setOf(LensWorkspace.DEFAULT_LENS_ID)
        )
        try {
            val result = WorkspaceBackupImportCoordinator(authenticated).apply(checkpoint)

            assertTrue("the file holds only the locked default lens", result is WorkspaceBackupImportResult.Failed)
            assertNotNull(db.lensWorkspaceDao().findById("work"))
        } finally {
            locks.delete(LensWorkspace.DEFAULT_LENS_ID)
        }
    }

    companion object {
        private const val PACKAGE = "com.example.checkpoint"
        private const val COMPONENT = "com.example.checkpoint.Main"
        private const val OPENS = 17L
        private const val BADGE = 3
        private const val COLOR = 0x123456
        private const val WORK_USER_ID = 10
    }
}
