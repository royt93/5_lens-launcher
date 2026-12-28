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
class ClearOrderForLensTest {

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
    fun `the callback sees the order already cleared`() = runBlocking {
        val dao = AppDatabase.getInstance().appPersistentDao()
        dao.setOrders(listOf(AppPersistent.defaults("p", "p.Main", "lens-a", 0).copy(orderNumber = 5)))
        var seenInCallback: List<Int>? = null
        AppPersistent.clearOrderForLensGuarded("lens-a") {
            seenInCallback = runBlocking { dao.getAllForLens("lens-a").map { it.orderNumber } }
        }
        assertEquals(listOf(-1), seenInCallback)
    }

    @Test
    fun `a broken database does not run the callback`() = runBlocking {
        AppDatabase.getInstance().openHelper.writableDatabase.execSQL("DROP TABLE APP_PERSISTENT")
        var ran = false
        AppPersistent.clearOrderForLensGuarded("lens-a") { ran = true }
        assertTrue("callback must not run after a failed write", !ran)
    }
}
