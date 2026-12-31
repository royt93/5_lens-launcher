package com.mckimquyen.util

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Resources
import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class UtilIconPackManagerLoadTest {
    private companion object {
        const val PACK = "com.pack.icons"
        const val APP = "com.some.app"
        const val COMPONENT = "ComponentInfo{com.some.app/com.some.app.Main}"
        const val APPFILTER = "<resources><item component=\"$COMPONENT\" drawable=\"some_app\"/></resources>"
    }

    /** Like a real asset stream: reading after close fails (ByteArrayInputStream.close does nothing). */
    private class StrictStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        private var closed = false
        override fun close() { closed = true }
        override fun read(): Int = checkOpen { super.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int = checkOpen { super.read(b, off, len) }
        private fun <T> checkOpen(block: () -> T): T {
            if (closed) throw java.io.IOException("Stream closed")
            return block()
        }
    }

    private fun managerFor(application: Application): UtilIconPackManager =
        UtilIconPackManager().also { manager ->
            val field = UtilIconPackManager::class.java.getDeclaredField("mApplication")
            field.isAccessible = true
            field.set(manager, application)
        }

    private fun IconPackOf(manager: UtilIconPackManager) = manager.IconPack().also { it.mPackageName = PACK }

    private fun drawablesOf(pack: UtilIconPackManager.IconPack): Map<*, *> {
        val field = pack.javaClass.getDeclaredField("mPackagesDrawables")
        field.isAccessible = true
        return field.get(pack) as Map<*, *>
    }

    private fun applicationWith(pm: PackageManager): Application = mock { on { packageManager } doReturn pm }

    @Test
    fun `an icon pack that ships appfilter only in assets is parsed`() {
        val assets = mock<AssetManager> { on { open("appfilter.xml") } doReturn StrictStream(APPFILTER.toByteArray()) }
        val resources = mock<Resources> {
            on { getIdentifier(any(), any(), any()) } doReturn 0
            on { getAssets() } doReturn assets
        }
        val pm = mock<PackageManager> { on { getResourcesForApplication(PACK) } doReturn resources }
        val pack = IconPackOf(managerFor(applicationWith(pm)))

        pack.load()

        assertEquals(mapOf(COMPONENT to "some_app"), drawablesOf(pack))
    }

    @Test
    fun `a pack that cannot be loaded is tried once, not once per app icon`() {
        val pm = mock<PackageManager> {
            on { getResourcesForApplication(PACK) } doThrow PackageManager.NameNotFoundException()
            on { getLaunchIntentForPackage(APP) } doReturn Intent().setComponent(ComponentName.unflattenFromString("$APP/$APP.Main"))
        }
        val pack = IconPackOf(managerFor(applicationWith(pm)))
        val fallback = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

        repeat(3) { assertSame(fallback, pack.getIconForPackage(APP, fallback)) }

        verify(pm, times(1)).getResourcesForApplication(PACK)
    }

    @Test
    fun `a pack that throws while loading is remembered as broken instead of parsed again for every app`() {
        var lookups = 0
        val packageManager = org.mockito.Mockito.mock(android.content.pm.PackageManager::class.java) { call ->
            if (call.method.name == "getResourcesForApplication") {
                lookups++
                throw IllegalStateException("broken pack")
            }
            null
        }
        val application = org.mockito.Mockito.mock(Application::class.java)
        org.mockito.Mockito.`when`(application.packageManager).thenReturn(packageManager)
        val pack = IconPackOf(managerFor(application))

        repeat(3) { pack.getIconFor(APP, "$APP.Main", null) }

        org.junit.Assert.assertEquals(1, lookups)
    }
}
