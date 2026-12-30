package com.mckimquyen.model

import androidx.room.Room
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
class BadgeWriteOrderTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        setInstance(db)
    }

    @After
    fun tearDown() {
        db.close()
        setInstance(null)
    }

    private fun setInstance(database: AppDatabase?) {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, database)
    }

    @Test
    fun `the last badge sent is the one that is stored`() = runBlocking {
        repeat(APPS) { app ->
            repeat(BURST) { AppPersistent.setNotificationCount("com.badge.a$app", "Main", BURST - it) }
            AppPersistent.setNotificationCount("com.badge.a$app", "Main", 0)
        }
        AppPersistent.awaitPendingWrites()

        val counts = db.appPersistentDao().getGlobalNotificationCounts()
        assertEquals("positive control: every app was written", APPS, counts.size)
        assertEquals("badges that came back after being cleared", emptyList<GlobalNotificationCount>(), counts.filter { it.count != 0 })
    }

    private companion object {
        const val APPS = 60
        const val BURST = 5
    }
}
