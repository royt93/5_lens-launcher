package com.mckimquyen.adt

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.model.App
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class AppIconReloaderTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val icon = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private val app = App(packageName = "pkg.a", iconCacheKey = "pkg.a/Main#1#none")

    private val stored = mutableMapOf<String, Bitmap>()
    private val delivered = mutableListOf<Bitmap>()
    private var loads = 0

    private fun reloader(scope: TestScope, load: suspend (Application, App) -> Bitmap?) =
        AppIconReloader(scope, load) { key, bitmap -> stored[key] = bitmap }

    @Test
    fun `a loaded icon is stored under the app key and handed to the row`() = runTest(UnconfinedTestDispatcher()) {
        val reloader = reloader(this) { _, _ -> loads++; icon }

        reloader.request(application, app) { delivered += it }

        assertSame(icon, stored[app.iconCacheKey])
        assertEquals(listOf(icon), delivered)
    }

    @Test
    fun `a second request for the same key while one is loading does not load again`() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Bitmap?>()
        val reloader = reloader(this) { _, _ -> loads++; gate.await() }

        reloader.request(application, app) { delivered += it }
        reloader.request(application, app) { delivered += it }
        gate.complete(icon)

        assertEquals(1, loads)
        assertEquals(1, delivered.size)
    }

    @Test
    fun `the key is free again after the load finishes`() = runTest(UnconfinedTestDispatcher()) {
        val reloader = reloader(this) { _, _ -> loads++; icon }

        reloader.request(application, app) { delivered += it }
        reloader.request(application, app) { delivered += it }

        assertEquals(2, loads)
    }

    @Test
    fun `a failed load is swallowed, delivers nothing and frees the key`() = runTest(UnconfinedTestDispatcher()) {
        var fail = true
        val reloader = reloader(this) { _, _ -> loads++; if (fail) error("boom") else icon }

        reloader.request(application, app) { delivered += it }
        assertTrue(delivered.isEmpty())
        assertTrue(stored.isEmpty())

        fail = false
        reloader.request(application, app) { delivered += it }
        assertEquals(listOf(icon), delivered)
    }

    @Test
    fun `an app without a loadable icon delivers nothing`() = runTest(UnconfinedTestDispatcher()) {
        val reloader = reloader(this) { _, _ -> loads++; null }

        reloader.request(application, app) { delivered += it }

        assertTrue(delivered.isEmpty())
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `an app with a blank cache key is never loaded`() = runTest(UnconfinedTestDispatcher()) {
        val reloader = reloader(this) { _, _ -> loads++; icon }

        reloader.request(application, app.copy(iconCacheKey = ""), { delivered += it })

        assertEquals(0, loads)
    }
}
