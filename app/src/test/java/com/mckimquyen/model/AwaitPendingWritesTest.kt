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
class AwaitPendingWritesTest {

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
    fun `a read after the wait sees the organization write that was still pending`() = runBlocking {
        repeat(20) { round ->
            val pkg = "pkg$round"
            AppPersistent.setOrganization(pkg, "$pkg.Main", true, null, PinnedZone.START)
            AppPersistent.awaitPendingWrites()
            val row = AppDatabase.getInstance().appPersistentDao().getAllForLens(AppPersistent.DEFAULT_LENS_ID)
                .single { it.packageName == pkg }
            assertEquals(PinnedZone.START.name, row.pinnedZone)
        }
    }

    @Test
    fun `waiting with nothing pending returns at once`() = runBlocking {
        AppPersistent.awaitPendingWrites()
    }
}
