package com.mckimquyen.adt

import androidx.room.Room
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.enums.SortType
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.util.UtilApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class AppAdapterHiddenOrderTest {
    private companion object {
        const val OTHER_LENS = "other"
    }

    private var database: AppDatabase? = null
    private val db get() = requireNotNull(database)

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        setDatabaseInstance(database)
        RAppsSingleton.instance.clearAllData()
    }

    @After
    fun tearDown() = runBlocking {
        AppPersistent.awaitPendingWrites()
        database?.close()
        setDatabaseInstance(null)
        RAppsSingleton.instance.clearAllData()
    }

    private fun setDatabaseInstance(value: AppDatabase?) {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, value)
    }

    private fun app(label: String, order: Int, visible: Boolean = true) =
        App(label = label, packageName = "pkg.$label", name = label, orderNumber = order, isVisible = visible)

    private suspend fun seed(apps: List<App>) {
        apps.forEach { app ->
            db.appPersistentDao().insertIfAbsent(
                AppPersistent.defaults(app.packageName.toString(), app.name.toString(), app.lensId, app.userId)
                    .copy(orderNumber = app.orderNumber, appVisible = app.isVisible)
            )
        }
        RAppsSingleton.instance.apps = ArrayList(apps)
    }

    private fun adapter(apps: List<App>) = AppAdapter(RuntimeEnvironment.getApplication(), ArrayList(apps))

    @Test
    fun `moving visible apps preserves the hidden follower after a database reload and unhide`() = runBlocking {
        val all = listOf(app("Zed", 0), app("Mid", 1), app("Ant", 2, visible = false), app("Top", 3))
        seed(all)

        adapter(all.filter { it.isVisible }).moveItem(2, 1)
        AppPersistent.awaitPendingWrites()

        val dao = db.appPersistentDao()
        val hidden = requireNotNull(dao.findByIdentifier(all[2].identifier))
        assertFalse("reordering must not unhide the app", hidden.appVisible)
        dao.updateVisibility(hidden.lensId, hidden.identifier, true)
        val reloaded = UtilApp.mergeLensPersistence(all, AppPersistent.DEFAULT_LENS_ID, SortType.LABEL_ASCENDING)
        assertEquals(listOf("Zed", "Top", "Mid", "Ant"), reloaded.map { it.label.toString() })
        assertEquals(listOf(0, 1, 2, 3), reloaded.map { it.orderNumber })
    }

    @Test
    fun `a hidden leading app stays first and another lens keeps its order`() = runBlocking {
        val all = listOf(app("Hidden", 0, visible = false), app("Zed", 1), app("Mid", 2))
        val other = app("Elsewhere", 9).copy(lensId = OTHER_LENS)
        seed(all + other)

        adapter(all.filter { it.isVisible }).moveItem(1, 0)
        AppPersistent.awaitPendingWrites()

        val reloaded = UtilApp.mergeLensPersistence(all, AppPersistent.DEFAULT_LENS_ID, SortType.LABEL_ASCENDING)
        assertEquals(listOf("Hidden", "Mid", "Zed"), reloaded.map { it.label.toString() })
        assertEquals(9, db.appPersistentDao().getAllForLens(OTHER_LENS).single().orderNumber)
    }

    @Test
    fun `a list without a snapshot still saves its visible order`() = runBlocking {
        val all = listOf(app("Zed", 0), app("Mid", 1))
        seed(all)
        RAppsSingleton.instance.clearAllData()

        adapter(all).moveItem(1, 0)
        AppPersistent.awaitPendingWrites()

        val reloaded = UtilApp.mergeLensPersistence(all, AppPersistent.DEFAULT_LENS_ID, SortType.LABEL_ASCENDING)
        assertEquals(listOf("Mid", "Zed"), reloaded.map { it.label.toString() })
    }

    @Test
    fun `saving an empty adapter does not renumber unrelated apps`() = runBlocking {
        val all = listOf(app("Hidden", 9, visible = false))
        seed(all)

        adapter(emptyList()).persistOrder()
        AppPersistent.awaitPendingWrites()

        assertEquals(9, db.appPersistentDao().getAll().single().orderNumber)
    }
}
