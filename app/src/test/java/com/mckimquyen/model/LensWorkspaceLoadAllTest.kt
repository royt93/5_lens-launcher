package com.mckimquyen.model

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
class LensWorkspaceLoadAllTest {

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

    @Test
    fun `an empty table is seeded with the default lens before the list is returned`() = runBlocking {
        val dao = AppDatabase.getInstance().lensWorkspaceDao()
        assertEquals("positive control: the table starts empty", 0, dao.getAll().size)
        val lenses = LensWorkspace.loadAllNow()
        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID), lenses.map { it.id })
    }

    @Test
    fun `an existing list is returned unchanged`() = runBlocking {
        val dao = AppDatabase.getInstance().lensWorkspaceDao()
        dao.insertOrUpdate(LensWorkspace("a", "A", 0))
        dao.insertOrUpdate(LensWorkspace("b", "B", 1))
        assertEquals(listOf("a", "b"), LensWorkspace.loadAllNow().map { it.id })
    }
}
