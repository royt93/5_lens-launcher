package com.mckimquyen.services

import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLauncherApps

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.mckimquyen.app.RApplication::class)
class ProfilePackageCallbackTest {
    private val own = Process.myUserHandle()
    private val work = UserHandle.getUserHandleForUid(WORK_UID)
    private var refreshes = 0
    private val callback = ProfilePackageCallback(own) { refreshes++ }

    @Test
    fun `every kind of change in a work profile asks for one refresh`() {
        callback.onPackageAdded(PKG, work)
        callback.onPackageRemoved(PKG, work)
        callback.onPackageChanged(PKG, work)
        callback.onPackagesAvailable(arrayOf(PKG), work, false)
        callback.onPackagesUnavailable(arrayOf(PKG), work, false)

        assertEquals(5, refreshes)
    }

    @Test
    fun `changes of the own user are left to the package broadcasts`() {
        callback.onPackageAdded(PKG, own)
        callback.onPackageRemoved(PKG, own)
        callback.onPackageChanged(PKG, own)

        assertEquals(0, refreshes)
    }

    @Test
    fun `the application registers the callback at startup`() {
        val launcherApps = RuntimeEnvironment.getApplication().getSystemService(LauncherApps::class.java)
        val field = ShadowLauncherApps::class.java.getDeclaredField("callbacks").apply { isAccessible = true }
        val registered = (field.get(shadowOf(launcherApps)) as Collection<*>).toString()
        assertTrue("got $registered", registered.contains(ProfilePackageCallback::class.java.simpleName))
    }

    private companion object {
        const val PKG = "com.work.app"
        const val WORK_UID = 1_000_001
    }
}
