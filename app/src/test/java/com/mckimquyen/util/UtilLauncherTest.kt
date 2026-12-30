package com.mckimquyen.util

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.ui.ActFakeLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UtilLauncherTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    private fun homeResolvedTo(packageName: String, label: String = packageName) {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                name = "$packageName.Home"
                applicationInfo = android.content.pm.ApplicationInfo().apply { this.packageName = packageName }
                nonLocalizedLabel = label
            }
            nonLocalizedLabel = label
        }
        shadowOf(application.packageManager).addResolveInfoForIntent(home, info)
    }

    @Test
    fun `this app is the default launcher when the home intent resolves to its own package`() {
        homeResolvedTo(application.packageName)

        assertTrue(UtilLauncher.isDefaultLauncher(application))
    }

    @Test
    fun `another launcher on top means this app is not the default`() {
        homeResolvedTo("com.other.launcher")

        assertFalse(UtilLauncher.isDefaultLauncher(application))
    }

    @Test
    fun `the system chooser means no default is set`() {
        homeResolvedTo("android")

        assertFalse(UtilLauncher.isDefaultLauncher(application))
    }

    @Test
    fun `the manifest alone already makes this app a home candidate with its own label`() {
        assertTrue(UtilLauncher.isDefaultLauncher(application))
        assertEquals(
            application.applicationInfo.loadLabel(application.packageManager).toString(),
            UtilLauncher.getNameHomeLauncher(application)
        )
    }

    @Test
    fun `without a default home app the system chooser is not shown as its name`() {
        homeResolvedTo("android", label = "Complete action using")
        assertEquals("Not set", UtilLauncher.getNameHomeLauncher(application))
    }

    @Test
    @Config(sdk = [28])
    fun `the not set wording follows the language picked in the app`() {
        homeResolvedTo("android", label = "Complete action using")
        val config = android.content.res.Configuration(application.resources.configuration).apply { setLocale(java.util.Locale("vi")) }
        val screen = application.createConfigurationContext(config)

        assertEquals("Chưa đặt", UtilLauncher.getNameHomeLauncher(application, screen))
    }

    @Test
    fun `the home launcher name is the label of whichever activity the home intent resolves to`() {
        homeResolvedTo("com.other.launcher", label = "Other Home")

        assertEquals("Other Home", UtilLauncher.getNameHomeLauncher(application))
    }

    @Test
    fun `when the home settings screen exists the chooser opens it and touches no component`() {
        val settings = Intent("android.settings.HOME_SETTINGS")
        shadowOf(application.packageManager).addResolveInfoForIntent(settings, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "HomeSettings" }
        })

        UtilLauncher.resetPreferredLauncherAndOpenChooser(application)

        assertEquals("android.settings.HOME_SETTINGS", shadowOf(application).nextStartedActivity.action)
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            application.packageManager.getComponentEnabledSetting(ComponentName(application, ActFakeLauncher::class.java))
        )
    }

    @Test
    fun `without a home settings screen the chooser opens a home intent and the fake launcher ends up back on default`() {
        val fake = ComponentName(application, ActFakeLauncher::class.java)
        val states = mutableListOf<Int>()
        val manager = application.packageManager

        UtilLauncher.resetPreferredLauncherAndOpenChooser(application)
        states += manager.getComponentEnabledSetting(fake)

        val started = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.categories.contains(Intent.CATEGORY_HOME))
        assertEquals(listOf(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT), states)
    }
}
