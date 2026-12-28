package com.mckimquyen.model

import androidx.room.Room
import com.mckimquyen.enums.SortType
import com.mckimquyen.util.UtilApp
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class AppLockAcrossLensesTest {
    private companion object {
        const val LENS_A = "default"
        const val LENS_B = "copy"
        const val PACKAGE = "com.example.locked"
        const val ACTIVITY = "Main"
    }

    private lateinit var db: AppDatabase
    private lateinit var dao: AppPersistentDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        dao = db.appPersistentDao()
        setInstance(db)
    }

    @After
    fun tearDown() {
        if (db.isOpen) db.close()
        setInstance(null)
    }

    private fun row(lensId: String) = AppPersistent(
        packageName = PACKAGE,
        name = ACTIVITY,
        identifier = AppPersistent.generateIdentifier(PACKAGE, ACTIVITY),
        lensId = lensId
    )

    private fun shell() = com.mckimquyen.model.App(
        id = 1, packageName = PACKAGE, name = ACTIVITY, label = "Locked", iconCacheKey = "k"
    )

    private fun isOpenedIn(lensId: String): Boolean = runBlocking {
        UtilApp.mergeLensPersistence(listOf(shell()), lensId, SortType.LABEL_ASCENDING).single().isOpened
    }

    @Test
    fun lockingInOneLensLocksTheAppInEveryLens() = runBlocking {
        dao.insertIfAbsent(row(LENS_B))
        dao.setOpened(row(LENS_A), false)

        assertFalse("lens A is locked", isOpenedIn(LENS_A))
        assertFalse("lens B, which has its own unlocked row, must be locked too", isOpenedIn(LENS_B))
        assertFalse("a lens that has no row yet must be locked too", isOpenedIn("never-seen"))
    }

    @Test
    fun unlockingInAnotherLensUnlocksTheAppEverywhere() = runBlocking {
        dao.insertIfAbsent(row(LENS_B))
        dao.setOpened(row(LENS_A), false)
        dao.setOpened(row(LENS_B), true)

        assertTrue(isOpenedIn(LENS_A))
        assertTrue(isOpenedIn(LENS_B))
        assertEquals(emptyList<String>(), dao.getLockedIdentifiers())
    }

    private fun setInstance(database: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, database)
    }
}
