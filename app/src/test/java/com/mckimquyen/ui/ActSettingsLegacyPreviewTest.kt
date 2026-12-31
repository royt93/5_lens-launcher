package com.mckimquyen.ui

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.LayoutBackup
import com.mckimquyen.model.LayoutBackupEntry
import com.mckimquyen.model.PinnedZone
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ActSettingsLegacyPreviewTest {
    @Test
    fun `legacy preview finds installed apps before the singleton loads`() {
        val app = RuntimeEnvironment.getApplication()
        val component = "com.example.preview.Main"
        shadowOf(app.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = "com.example.preview"; name = component }
            }
        )
        val backup = LayoutBackup(LayoutBackup.SCHEMA_VERSION_V1, 0L, entries = listOf(
            LayoutBackupEntry("com.example.preview", component, 0, true, true, true, null, PinnedZone.NONE.name)
        ))
        RAppsSingleton.instance.clearAllData()
        Robolectric.buildActivity(ActSettings::class.java).setup().use { controller ->
            val activity = controller.get()
            activity.showLayoutImportPreview(backup)
            val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
            while (activity.layoutImportDialog == null && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(POLL_MS)
            }
            assertTrue("a real installed component must get a preview even before the scan", activity.layoutImportDialog?.isShowing == true)
        }
        RAppsSingleton.instance.clearAllData()
    }

    companion object {
        private const val WAIT_SECONDS = 5L
        private const val POLL_MS = 10L
    }
}
