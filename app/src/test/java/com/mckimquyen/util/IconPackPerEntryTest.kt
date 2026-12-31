package com.mckimquyen.util

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.AssetManager
import android.content.res.Resources.NotFoundException
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.room.Room
import com.mckimquyen.R
import com.mckimquyen.app.RApplication
import com.mckimquyen.model.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

/** One package, two launcher entries: the pack draws the main one red, the camera one green, and does not know the third. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class IconPackPerEntryTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var application: RApplication
    private lateinit var packageManager: PackageManager
    private lateinit var packResources: Resources
    private lateinit var database: AppDatabase

    private fun drawable(color: Int) =
        BitmapDrawable(context.resources, Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) })

    private fun activity(pkg: String, cls: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = pkg
            name = cls
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        }
    }

    @Before
    fun setUp() {
        val filter = listOf(MAIN to "main_icon", CAMERA to "camera_icon").joinToString("", "<resources>", "</resources>") { (cls, icon) ->
            "<item component=\"ComponentInfo{$APP/$cls}\" drawable=\"$icon\"/>"
        }
        val assets = mock<AssetManager> { on { open("appfilter.xml") } doAnswer { ByteArrayInputStream(filter.toByteArray()) } }
        packResources = mock<Resources> {
            on { getIdentifier(any(), any(), any()) } doReturn 0
            on { getIdentifier(eq("main_icon"), any(), any()) } doReturn 1
            on { getIdentifier(eq("camera_icon"), any(), any()) } doReturn 2
            on { getAssets() } doReturn assets
            on { getDrawable(eq(1), org.mockito.kotlin.anyOrNull()) } doReturn drawable(Color.RED)
            on { getDrawable(eq(2), org.mockito.kotlin.anyOrNull()) } doReturn drawable(Color.GREEN)
        }
        packageManager = mock {
            on { queryIntentActivities(any<Intent>(), any<Int>()) } doAnswer { call ->
                when (call.getArgument<Intent>(0).action) {
                    Intent.ACTION_MAIN -> listOf(MAIN, CAMERA, OTHER).map { activity(APP, it) }
                    PACK_ACTION -> listOf(activity(PACK, "Pack"))
                    else -> emptyList()
                }
            }
            on { getApplicationInfo(any<String>(), any<Int>()) } doAnswer { call -> ApplicationInfo().apply { packageName = call.getArgument(0) } }
            on { getApplicationLabel(any()) } doReturn "Pack"
            on { getPackageInfo(any<String>(), any<Int>()) } doAnswer { call -> PackageInfo().apply { packageName = call.getArgument(0) } }
            on { getResourcesForApplication(any<ApplicationInfo>()) } doReturn context.resources
            on { getResourcesForApplication(PACK) } doReturn packResources
            on { getApplicationIcon(any<String>()) } doReturn drawable(Color.BLUE)
            on { getLaunchIntentForPackage(APP) } doReturn Intent().setComponent(ComponentName(APP, MAIN))
        }
        val resources = mock<Resources> { on { getStringArray(R.array.icon_pack_launchers) } doReturn arrayOf(PACK_ACTION) }
        val pm = packageManager
        application = object : RApplication() {
            override fun getApplicationContext() = context
            override fun getPackageManager() = pm
            override fun getResources() = resources
        }
        UtilSettings(context).saveIconPackPackageName(PACK)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        setDatabase(database)
    }

    @After
    fun tearDown() {
        database.close()
        setDatabase(null)
    }

    private fun setDatabase(value: AppDatabase?) =
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, value)

    private fun colour(icon: Bitmap?) = requireNotNull(icon).getPixel(icon.width / 2, icon.height / 2)

    @Test
    fun `each launcher entry of a package gets its own icon from the pack`() = runBlocking {
        val shells = UtilApp.getAppShells(packageManager, context, application, PACK)
        assertEquals(listOf(Color.RED, Color.GREEN, Color.BLUE), listOf(MAIN, CAMERA, OTHER).map { cls -> colour(shells.single { it.name == cls }.icon) })
    }

    @Test
    fun `an icon loaded again after it left the cache is the same one`() = runBlocking {
        val icons = listOf(MAIN, CAMERA, OTHER).map { UtilApp.loadSingleAppIcon(application, APP, 0, it) }
        assertEquals(listOf(Color.RED, Color.GREEN, Color.BLUE), icons.map(::colour))
    }

    @Test
    fun `a pack that throws for one drawable keeps that app with its own icon`() = runBlocking {
        org.mockito.Mockito.`when`(packResources.getDrawable(eq(1), org.mockito.kotlin.anyOrNull()))
            .thenThrow(NotFoundException("broken pack entry"))

        val shells = UtilApp.getAppShells(packageManager, context, application, PACK)

        assertEquals(listOf(Color.BLUE, Color.GREEN, Color.BLUE), listOf(MAIN, CAMERA, OTHER).map { cls -> colour(shells.single { it.name == cls }.icon) })
        assertEquals(Color.BLUE, colour(UtilApp.loadSingleAppIcon(application, APP, 0, MAIN)))
    }

    @Test
    fun `an app whose own icon cannot be drawn does not empty the whole list`() = runBlocking {
        org.mockito.Mockito.`when`(packageManager.getApplicationIcon(APP)).thenThrow(IllegalStateException("broken drawable"))
        org.mockito.Mockito.`when`(packageManager.getResourcesForApplication(org.mockito.kotlin.any<ApplicationInfo>()))
            .thenThrow(RuntimeException("broken resources"))

        val shells = UtilApp.getAppShells(packageManager, context, application, PACK)

        assertEquals(3, shells.size)
    }

    @Test
    fun `an icon too large for memory does not empty the whole list`() = runBlocking {
        org.mockito.Mockito.`when`(packageManager.getResourcesForApplication(org.mockito.kotlin.any<ApplicationInfo>()))
            .thenThrow(OutOfMemoryError("huge icon"))

        assertEquals(3, UtilApp.getAppShells(packageManager, context, application, PACK).size)
    }

    private companion object {
        const val PACK = "com.pack.icons"
        const val PACK_ACTION = "com.pack.THEME"
        const val APP = "com.some.camera"
        const val MAIN = "com.some.camera.Main"
        const val CAMERA = "com.some.camera.Director"
        const val OTHER = "com.some.camera.Other"
    }
}
