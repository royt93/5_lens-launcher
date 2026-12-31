package com.mckimquyen.ui.home

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.core.net.toUri
import com.mckimquyen.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** Android no longer shows the dialog once a permission is refused for good, so the tap has to lead to the app settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HomeQuickActionBlockedPermissionTest {
    private lateinit var controller: ActivityController<Activity>
    private val activity get() = controller.get()

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(Activity::class.java)
        activity.setTheme(R.style.AppTheme_NoActionBar)
        controller.setup()
        val settings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData("package:${activity.packageName}".toUri())
        shadowOf(activity.packageManager).addResolveInfoForIntent(settings, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "AppInfo" }
        })
    }

    @After
    fun tearDown() {
        controller.pause().stop().destroy()
    }

    private fun refuseLocation() = answer(
        HomeQuickActionDelegate.REQUEST_CODE_WIFI_SSID,
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        intArrayOf(PackageManager.PERMISSION_DENIED, PackageManager.PERMISSION_DENIED)
    )

    private fun answer(requestCode: Int, permissions: Array<String>, results: IntArray) {
        val delegate = HomeQuickActionDelegate(object : HomeQuickActionHost {
            override fun activity() = this@HomeQuickActionBlockedPermissionTest.activity
            override fun searchText(): CharSequence = ""
            override fun hideSearch() {}
            override fun refreshWebSearchFallback() {}
        })
        mapOf(
            "quickActionRow" to View(activity), "quickActionDivider" to View(activity),
            "tvQuickActionLabel" to TextView(activity), "tvQuickActionValue" to TextView(activity)
        ).forEach { (name, view) -> HomeQuickActionDelegate::class.java.getDeclaredField(name).apply { isAccessible = true }.set(delegate, view) }
        delegate.onPermissionResult(requestCode, permissions, results)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `granting only approximate location offers the app settings`() {
        shadowOf(activity.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION, true)

        answer(
            HomeQuickActionDelegate.REQUEST_CODE_WIFI_SSID,
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            intArrayOf(PackageManager.PERMISSION_DENIED, PackageManager.PERMISSION_GRANTED)
        )

        assertEquals("This permission is turned off for the launcher.", message())
    }

    private fun message() = activity.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)?.text?.toString()

    @Test
    fun `a permission refused for good offers the app settings`() {
        refuseLocation()

        assertEquals("This permission is turned off for the launcher.", message())
        activity.findViewById<View>(com.google.android.material.R.id.snackbar_action).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(activity).nextStartedActivity?.action)
    }

    @Test
    fun `a first refusal stays quiet`() {
        shadowOf(activity.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION, true)

        refuseLocation()

        assertNull(message())
    }
}
