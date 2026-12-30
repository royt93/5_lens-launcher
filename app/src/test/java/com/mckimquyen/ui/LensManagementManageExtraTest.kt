package com.mckimquyen.ui

import android.app.Application
import android.content.Intent
import android.os.Looper
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LensManagementManageExtraTest {

    private fun LensManagementActivity.editing(): Boolean =
        LensManagementActivity::class.java.getDeclaredField("editingGroups").apply { isAccessible = true }.getBoolean(this)

    private fun settle() = repeat(30) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }

    @Test
    fun `leaving group edit mode survives a recreate`() {
        AppDatabase.init(RuntimeEnvironment.getApplication())
        runBlocking { AppDatabase.getInstance().lensWorkspaceDao().insertOrUpdate(LensWorkspace("managed", "Work")) }
        val controller = Robolectric.buildActivity(
            LensManagementActivity::class.java,
            Intent().putExtra(LensManagementActivity.EXTRA_MANAGE_LENS_ID, "managed")
        ).setup()
        settle()
        assertEquals("positive control: opened in edit mode", true, controller.get().editing())
        controller.get().toggleEditModeForTest()
        assertEquals(false, controller.get().editing())

        controller.recreate()
        settle()

        assertEquals(false, controller.get().editing())
        controller.pause().stop().destroy()
    }
}
