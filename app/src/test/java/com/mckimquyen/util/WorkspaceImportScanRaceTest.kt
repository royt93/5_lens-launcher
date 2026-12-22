package com.mckimquyen.util

import android.app.Application
import androidx.room.Room
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.enums.SortType
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.services.AppRefreshSnapshot
import com.mckimquyen.services.AppRefreshState
import com.mckimquyen.services.TaskUpdateApps
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * After an import, RAppsSingleton is rebuilt from Room outside TaskUpdateApps' generation guard. A scan that read Room
 * before the import can therefore still commit after it. The real scan, import and Room are used; only the scan's
 * hand-off is held with a gate so the interleaving is deterministic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class WorkspaceImportScanRaceTest {
    private lateinit var application: Application
    private lateinit var database: AppDatabase
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        application = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java).build()
        setDatabaseInstance(database)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        RAppsSingleton.instance.clearAllData()
    }

    @After
    fun tearDown() {
        scope.cancel()
        RAppsSingleton.instance.clearAllData()
        if (database.isOpen) database.close()
        setDatabaseInstance(null)
    }

    @Test
    fun `a scan that starts after the import keeps the imported favourite`() = runBlocking {
        val backup = seedPhoneNotFavouriteAndBackupFavourite()

        assertEquals(WorkspaceBackupImportResult.Applied, importBackup(backup))
        assertTrue("positive control: the import rebuilt memory", isFavouriteInMemory())

        val task = scanTask { AppRefreshSnapshot.fromLoaded(readRoomNow()) }
        task.execute()
        awaitReady(task)

        assertTrue("a scan that read Room after the import must keep the imported state", isFavouriteInMemory())
    }

    @Test
    fun `a scan that read Room before the import must not undo it when it commits afterwards`() = runBlocking {
        val backup = seedPhoneNotFavouriteAndBackupFavourite()
        val scanReadRoom = CompletableDeferred<Unit>()
        val releaseScan = CompletableDeferred<Unit>()
        val task = scanTask {
            val readBeforeImport = readRoomNow()
            scanReadRoom.complete(Unit)
            releaseScan.await()
            AppRefreshSnapshot.fromLoaded(readBeforeImport)
        }

        task.execute()
        awaitOrReport(task, "the scan never read Room") { scanReadRoom.await() }
        assertFalse("positive control: the scan read the pre-import state", isFavouriteInMemory())

        assertEquals(WorkspaceBackupImportResult.Applied, importBackup(backup, task))
        assertTrue("positive control: the import rebuilt memory", isFavouriteInMemory())

        releaseScan.complete(Unit)
        awaitReady(task)

        assertTrue("the stale scan overwrote the import; the next drag would write the old state back", isFavouriteInMemory())
    }

    private suspend fun seedPhoneNotFavouriteAndBackupFavourite(): LayoutBackup {
        val workspaceDao = database.lensWorkspaceDao()
        val identifier = AppPersistent.generateIdentifier(PACKAGE, NAME)
        workspaceDao.replaceWorkspace(
            listOf(LensWorkspace.createDefault()),
            listOf(AppPersistent(packageName = PACKAGE, name = NAME, identifier = identifier, isFavorite = true))
        )
        val backup = LayoutBackupSnapshotFactory.create(
            workspaceDao.getAll(),
            database.appPersistentDao().getAllRows(),
            listOf(LensAppSettingsBackup(LensWorkspace.DEFAULT_LENS_ID, LensAppScope.ALL, emptySet(), false)),
            EXPORTED_AT
        )
        workspaceDao.replaceWorkspace(
            listOf(LensWorkspace.createDefault()),
            listOf(AppPersistent(packageName = PACKAGE, name = NAME, identifier = identifier, isFavorite = false))
        )
        RAppsSingleton.instance.apps = arrayListOf(App(label = LABEL, packageName = PACKAGE, name = NAME, isFavorite = false))
        return backup
    }

    private suspend fun importBackup(backup: LayoutBackup, pipeline: TaskUpdateApps? = null): WorkspaceBackupImportResult =
        WorkspaceBackupImportCoordinator(WorkspaceBackupRoomStore(application, pipeline)).apply(backup)

    private suspend fun readRoomNow(): List<App> = UtilApp.mergeLensPersistence(
        listOf(App(label = LABEL, packageName = PACKAGE, name = NAME)),
        LensWorkspace.DEFAULT_LENS_ID,
        SortType.LABEL_ASCENDING
    )

    private fun scanTask(loader: suspend () -> AppRefreshSnapshot) = TaskUpdateApps(
        packageManager = application.packageManager,
        context = application,
        application = application,
        scope = scope,
        ioDispatcher = Dispatchers.Default,
        mainDispatcher = Dispatchers.Default,
        debounceMillis = 0,
        loader = loader
    )

    private suspend fun awaitReady(task: TaskUpdateApps) {
        awaitOrReport(task, "the scan never became Ready") { task.state.first { it is AppRefreshState.Ready } }
    }

    private suspend fun awaitOrReport(task: TaskUpdateApps, what: String, block: suspend () -> Unit) {
        try {
            withTimeout(WAIT_MS) { block() }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            val state = task.state.value
            val cause = (state as? AppRefreshState.Error)?.cause
            throw AssertionError("$what; state=$state cause=${cause?.stackTraceToString()?.take(900)}", timeout)
        }
    }

    private fun isFavouriteInMemory(): Boolean = RAppsSingleton.instance.findApp(PACKAGE, NAME)?.isFavorite == true

    private fun setDatabaseInstance(instance: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, instance)
    }

    private companion object {
        const val PACKAGE = "com.example.race"
        const val NAME = "com.example.race.Main"
        const val LABEL = "Race"
        const val EXPORTED_AT = 10L
        const val WAIT_MS = 10_000L
    }
}
