package com.mckimquyen.model

import androidx.room.Room
import com.mckimquyen.enums.SortType
import com.mckimquyen.util.UtilApp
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
class NotificationCountAcrossLensesTest {
    private companion object {
        const val LENS_A = "default"
        const val LENS_B = "copy"
        const val PACKAGE = "com.example.mail"
        const val ACTIVITY = "Main"
        const val BADGE = 7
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

    private fun shell() = App(id = 1, packageName = PACKAGE, name = ACTIVITY, label = "Mail", iconCacheKey = "k")

    private fun badgeIn(lensId: String): Int = runBlocking {
        UtilApp.mergeLensPersistence(listOf(shell()), lensId, SortType.LABEL_ASCENDING).single().notificationCount
    }

    @Test
    fun aBadgeSentWhileAnotherLensWasOpenShowsInALensWithNoRowOfItsOwn() = runBlocking {
        dao.setNotificationCount(row(LENS_A), BADGE)

        assertEquals("positive control: the lens that owns the row shows it", BADGE, badgeIn(LENS_A))
        assertEquals(BADGE, badgeIn(LENS_B))
    }

    @Test
    fun aLensRowCreatedLaterByAPinDoesNotHideTheBadge() = runBlocking {
        dao.setNotificationCount(row(LENS_A), BADGE)
        dao.insertIfAbsent(row(LENS_B))

        assertEquals(BADGE, badgeIn(LENS_B))
    }

    @Test
    fun clearingTheBadgeClearsItInEveryLens() = runBlocking {
        dao.setNotificationCount(row(LENS_A), BADGE)
        dao.insertIfAbsent(row(LENS_B))
        dao.setNotificationCount(row(LENS_A), 0)

        assertEquals(0, badgeIn(LENS_A))
        assertEquals(0, badgeIn(LENS_B))
    }

    private fun setInstance(database: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, database)
    }
}
