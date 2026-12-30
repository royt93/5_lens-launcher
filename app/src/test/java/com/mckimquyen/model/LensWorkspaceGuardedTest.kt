package com.mckimquyen.model

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LensWorkspaceGuardedTest {
    private val delivered = ArrayList<List<String>>()

    private fun setDatabaseInstance(database: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, database)
    }

    @Before
    fun setup() {
        setDatabaseInstance(null)
        val context = RuntimeEnvironment.getApplication()
        context.getDatabasePath("app_persistent.db").delete()
        AppDatabase.init(context)
    }

    @After
    fun tearDown() {
        AppDatabase.getInstance().close()
        setDatabaseInstance(null)
    }

    private fun breakDatabase() =
        AppDatabase.getInstance().openHelper.writableDatabase.execSQL("DROP TABLE LENS_WORKSPACE")

    private val onLenses: (List<LensWorkspace>) -> Unit = { delivered.add(it.map(LensWorkspace::name)) }

    @Test
    fun `rename delivers the new list when the database works`() = runBlocking {
        val dao = AppDatabase.getInstance().lensWorkspaceDao()
        val lens = LensWorkspace("a", "A", 0)
        dao.insertOrUpdate(lens)
        LensWorkspace.renameLensGuarded(lens, "Renamed", onLenses)
        assertEquals(listOf(listOf("Renamed")), delivered)
    }

    @Test
    fun `rename on a broken database neither throws nor reports success`() = runBlocking {
        val lens = LensWorkspace("a", "A", 0)
        AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(lens)
        breakDatabase()
        LensWorkspace.renameLensGuarded(lens, "Renamed", onLenses)
        assertTrue("onDone must not run after a failure (got $delivered)", delivered.isEmpty())
    }

    @Test
    fun `delete on a broken database neither throws nor reports success`() = runBlocking {
        AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace("a", "A", 0))
        breakDatabase()
        LensWorkspace.deleteLensGuarded("a", onLenses)
        assertTrue(delivered.isEmpty())
    }

    @Test
    fun `create on a broken database neither throws nor reports success`() = runBlocking {
        breakDatabase()
        var created = false
        LensWorkspace.createLensGuarded("New", "default") { _, _ -> created = true }
        assertTrue("onDone must not run after a failure", !created)
    }

    @Test
    fun `seeding the default lens on a broken database does not throw`() = runBlocking {
        breakDatabase()
        LensWorkspace.seedDefaultIfAbsentNow()
    }

    @Test
    fun `startup bootstrap on a broken database does not throw`() = runBlocking {
        breakDatabase()
        com.mckimquyen.util.LayoutBackupIo.bootstrapWorkspaceNow(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `startup bootstrap seeds the default lens when the database works`() = runBlocking {
        com.mckimquyen.util.LayoutBackupIo.bootstrapWorkspaceNow(RuntimeEnvironment.getApplication())
        assertEquals(
            listOf(LensWorkspace.DEFAULT_LENS_ID),
            AppDatabase.getInstance().lensWorkspaceDao().getAll().map(LensWorkspace::id)
        )
    }

    @Test
    fun `loadAll delivers the lenses when the database works`() = runBlocking {
        AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace("a", "A", 0))
        LensWorkspace.loadAllGuarded(onLenses)
        assertEquals(listOf(listOf("A")), delivered)
    }

    @Test
    fun `loadAll on a broken database neither throws nor reports success`() = runBlocking {
        breakDatabase()
        LensWorkspace.loadAllGuarded(onLenses)
        assertTrue(delivered.isEmpty())
    }
}
