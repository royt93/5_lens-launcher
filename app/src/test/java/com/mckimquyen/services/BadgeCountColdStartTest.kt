package com.mckimquyen.services

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BadgeCountColdStartTest {
    private companion object {
        const val PACKAGE = "com.cold.mail"
        const val MAIN = "com.cold.mail.Main"
        const val SECOND = "com.cold.mail.Compose"
    }

    private fun resolve(pkg: String, cls: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply { packageName = pkg; name = cls; applicationInfo = android.content.pm.ApplicationInfo().also { it.packageName = pkg } }
    }

    @Test
    fun launcherActivitiesOfAPackageAreFoundStraightFromPackageManager() {
        val pm = ApplicationProvider.getApplicationContext<android.content.Context>().packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(PACKAGE)
        shadowOf(pm).addResolveInfoForIntent(query, listOf(resolve(PACKAGE, MAIN), resolve(PACKAGE, SECOND)))

        assertEquals(listOf(MAIN, SECOND), BadgeCountReceiver.launcherActivityNames(pm, PACKAGE))
    }

    @Test
    fun aPackageWithNoLauncherActivityGivesNothing() {
        val pm = ApplicationProvider.getApplicationContext<android.content.Context>().packageManager
        assertTrue(BadgeCountReceiver.launcherActivityNames(pm, "com.not.installed").isEmpty())
    }
}
