package com.mckimquyen.model

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigration13To14IntegrationTest {
    @Test
    fun migrationRestoresIdentifierIndexAndPreservesData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "migration-13-14-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { sqlite ->
            sqlite.execSQL("CREATE TABLE APP_PERSISTENT (ID INTEGER PRIMARY KEY AUTOINCREMENT, PACKAGE_NAME TEXT, NAME TEXT, IDENTIFIER TEXT NOT NULL, OPEN_COUNT INTEGER NOT NULL, ORDER_NUMBER INTEGER NOT NULL, APP_VISIBLE INTEGER NOT NULL, APP_OPENED INTEGER NOT NULL, PALETTE_COLOR INTEGER NOT NULL DEFAULT 0, IS_FAVORITE INTEGER NOT NULL DEFAULT 0, FOLDER_NAME TEXT, PINNED_ZONE TEXT NOT NULL DEFAULT 'NONE', LENS_ID TEXT NOT NULL DEFAULT 'default', NOTIFICATION_COUNT INTEGER NOT NULL DEFAULT 0)")
            sqlite.execSQL("CREATE UNIQUE INDEX index_APP_PERSISTENT_LENS_ID_IDENTIFIER ON APP_PERSISTENT (LENS_ID, IDENTIFIER)")
            sqlite.execSQL("CREATE TABLE LENS_WORKSPACE (ID TEXT NOT NULL, NAME TEXT NOT NULL, ORDER_INDEX INTEGER NOT NULL DEFAULT 0, CREATED_AT INTEGER NOT NULL DEFAULT 0, GROUP_NAME TEXT, PRIMARY KEY(ID))")
            sqlite.execSQL("INSERT INTO LENS_WORKSPACE VALUES ('default','Lens 1',0,0,NULL)")
            sqlite.execSQL("INSERT INTO APP_PERSISTENT (PACKAGE_NAME,NAME,IDENTIFIER,OPEN_COUNT,ORDER_NUMBER,APP_VISIBLE,APP_OPENED,LENS_ID) VALUES ('pkg','Main','pkg-Main',42,3,1,1,'default')")
            sqlite.version = 13
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_13_14)
            .build()
        try {
            assertEquals(42L, db.appPersistentDao().findByIdentifier("default", "pkg-Main")?.openCount)
            val indexes = db.openHelper.writableDatabase.query("PRAGMA index_list('APP_PERSISTENT')").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name"))) }
            }
            assertTrue("migration must restore the identifier lookup index", "index_APP_PERSISTENT_IDENTIFIER" in indexes)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
