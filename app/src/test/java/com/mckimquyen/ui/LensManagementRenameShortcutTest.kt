package com.mckimquyen.ui

import android.content.DialogInterface
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.core.content.pm.ShortcutManagerCompat
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.LensShortcuts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LensManagementRenameShortcutTest {

    @Test
    fun `renaming a lens renames its launcher shortcut`() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.init(context)
        val work = LensWorkspace("rename-work", "Work", orderIndex = 1)
        runBlocking {
            val dao = AppDatabase.getInstance().lensWorkspaceDao()
            dao.insertIfAbsent(LensWorkspace.createDefault())
            dao.insertOrUpdate(work)
        }
        LensShortcuts.refresh(context, listOf(LensWorkspace.createDefault(), work))
        fun labels() = ShortcutManagerCompat.getDynamicShortcuts(context).map { it.shortLabel.toString() }
        assertTrue("positive control", "Work" in labels())
        val controller = Robolectric.buildActivity(LensManagementActivity::class.java).setup()

        LensManagementActivity::class.java.getDeclaredMethod("showRenameLensDialog", LensWorkspace::class.java, String::class.java)
            .apply { isAccessible = true }.invoke(controller.get(), work, "Office")
        shadowOf(Looper.getMainLooper()).idle()
        (controller.get().lensGroupDialogForTest as AlertDialog).getButton(DialogInterface.BUTTON_POSITIVE).performClick()

        val deadline = System.currentTimeMillis() + 5_000
        while ("Office" !in labels() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("shortcuts are ${labels()}", "Office" in labels())
        controller.pause().stop().destroy()
    }
}
