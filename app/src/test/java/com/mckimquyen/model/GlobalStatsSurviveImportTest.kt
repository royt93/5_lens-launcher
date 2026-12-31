package com.mckimquyen.model

import androidx.room.Room
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.util.LayoutImportApplier
import com.mckimquyen.util.WorkspaceBackupRoomStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class GlobalStatsSurviveImportTest {
    private lateinit var db: AppDatabase
    private val id = AppPersistent.generateIdentifier(PKG, NAME)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        setInstance(db)
        db.lensWorkspaceDao().insertIfAbsent(LensWorkspace.createDefault())
        RAppsSingleton.instance.apps = arrayListOf(App(label = "Mail", packageName = PKG, name = NAME))
    }

    @After
    fun tearDown() {
        RAppsSingleton.instance.apps = arrayListOf()
        db.close()
        setInstance(null)
    }

    private fun setInstance(database: AppDatabase?) {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, database)
    }

    private fun usedRow(lens: String) =
        AppPersistent.defaults(PKG, NAME, lens).copy(openCount = OPENS, notificationCount = BADGE, paletteColor = COLOR)

    private fun freshRow(lens: String) = AppPersistent.defaults(PKG, NAME, lens)

    private suspend fun seed(vararg rows: AppPersistent) = rows.forEach { db.appPersistentDao().insert(it) }

    private suspend fun assertStatsKept() {
        val dao = db.appPersistentDao()
        assertEquals(OPENS, dao.getMaxOpenCount(id))
        assertEquals(BADGE, dao.getGlobalNotificationCounts().single { it.identifier == id }.count)
        assertEquals(COLOR, dao.getAllRows().first { it.identifier == id }.paletteColor)
    }

    @Test
    fun `a v1 import keeps the counts when a later lens row is still at zero`() = runBlocking {
        seed(usedRow(LensWorkspace.DEFAULT_LENS_ID), freshRow("work"))
        val backup = LayoutBackup(schemaVersion = LayoutBackup.SCHEMA_VERSION_V1, exportedAt = 1L, entries = listOf(LayoutBackupEntry(PKG, NAME, 0, true, true, false, null, PinnedZone.NONE.name)))

        WorkspaceBackupRoomStore(RuntimeEnvironment.getApplication(), installedLegacyIds = { setOf(id) }).applyLegacyV1(LayoutImportApplier.planV1(backup))

        val default = db.appPersistentDao().findByIdentifier(LensWorkspace.DEFAULT_LENS_ID, id)
        assertEquals("positive control: the file was applied", 0, default?.orderNumber)
        assertEquals(OPENS, default?.openCount)
        assertEquals(BADGE, default?.notificationCount)
        assertEquals(COLOR, default?.paletteColor)
    }

    @Test
    fun `a v2 import keeps the counts when the first lens row is still at zero`() = runBlocking {
        seed(freshRow(LensWorkspace.DEFAULT_LENS_ID), usedRow("work"))
        db.lensWorkspaceDao().replaceWorkspace(
            listOf(LensWorkspace.createDefault()),
            listOf(AppPersistent.defaults(PKG, NAME))
        )
        assertStatsKept()
    }

    private companion object {
        const val PKG = "com.example.mail"
        const val NAME = "Main"
        const val OPENS = 50L
        const val BADGE = 4
        const val COLOR = 0xFF336699.toInt()
    }
}
