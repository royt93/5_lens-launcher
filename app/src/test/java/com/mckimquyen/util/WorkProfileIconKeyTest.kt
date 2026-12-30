package com.mckimquyen.util

import android.app.Application
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.room.Room
import com.mckimquyen.model.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUserManager

/** An app that exists only in the work profile must get a new icon cache key when it is updated. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WorkProfileIconKeyTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val work = UserHandle.getUserHandleForUid(WORK_UID)
    private val appInfo = ApplicationInfo().apply { packageName = PKG }
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        setInstance(db)
        val userManager = shadowOf(context.getSystemService(UserManager::class.java))
        userManager.addProfile(Process.myUserHandle().hashCode(), work.hashCode(), "work", 0)
        userManager.setSerialNumberForUser(work, WORK_SERIAL)
        userManager.setUserState(work, ShadowUserManager.UserState.STATE_RUNNING_UNLOCKED)
        val info = Mockito.mock(LauncherActivityInfo::class.java)
        Mockito.`when`(info.componentName).thenReturn(ComponentName(PKG, NAME))
        Mockito.`when`(info.label).thenReturn("Work")
        Mockito.`when`(info.user).thenReturn(work)
        Mockito.`when`(info.applicationInfo).thenReturn(appInfo)
        shadowOf(context.getSystemService(LauncherApps::class.java)).addActivity(work, info)
    }

    @After
    fun tearDown() {
        db.close()
        setInstance(null)
    }

    private fun setInstance(database: AppDatabase?) {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, database)
    }

    private fun workKey(sourceDir: String): String = runBlocking {
        appInfo.sourceDir = sourceDir
        val directory = LauncherAppsDirectory(context)
        assertEquals("positive control: the work app is listed", listOf(PKG), directory.appsOf(WORK_SERIAL.toInt()).map { it.packageName })
        UtilApp.getAppShells(context.packageManager, context, context, "").single { it.packageName == PKG }.iconCacheKey
    }

    @Test
    fun `an update changes the key and an unchanged app keeps it`() {
        val first = workKey("/data/app/~~a/com.work.only-1/base.apk")
        assertEquals(first, workKey("/data/app/~~a/com.work.only-1/base.apk"))
        assertNotEquals(first, workKey("/data/app/~~b/com.work.only-2/base.apk"))
    }

    private companion object {
        const val PKG = "com.work.only"
        const val NAME = "Main"
        const val WORK_UID = 1_000_001
        const val WORK_SERIAL = 10L
    }
}
