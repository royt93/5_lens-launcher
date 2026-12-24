package com.mckimquyen.adt

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.R
import com.mckimquyen.model.App
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppAdapterIconReloadTest {
    private val context: Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.AppTheme)
    private val appA = App(label = "A", packageName = "pkg.a", name = "Main", iconCacheKey = "pkg.a/Main#1#none")
    private val appB = App(label = "B", packageName = "pkg.b", name = "Main", iconCacheKey = "pkg.b/Main#1#none")
    private val iconA = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private val iconB = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)

    private fun shownBitmap(view: ImageView): Bitmap? = (view.drawable as? BitmapDrawable)?.bitmap

    private fun adapterWithGatedLoads(scope: TestScope, gates: Map<String, CompletableDeferred<Bitmap?>>): AppAdapter {
        val adapter = AppAdapter(context, mutableListOf(appA, appB))
        val reloader = AppIconReloader(scope, { _: Application, app: App -> gates.getValue(app.iconCacheKey).await() }) { _, _ -> }
        AppAdapter::class.java.getDeclaredField("mIconReloader").apply { isAccessible = true }.set(adapter, reloader)
        return adapter
    }

    @Test
    fun `a late icon for a recycled row never lands on the row's new app`() = runTest(UnconfinedTestDispatcher()) {
        val gateA = CompletableDeferred<Bitmap?>()
        val gateB = CompletableDeferred<Bitmap?>()
        val adapter = adapterWithGatedLoads(this, mapOf(appA.iconCacheKey to gateA, appB.iconCacheKey to gateB))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        val iconView = holder.itemView.findViewById<ImageView>(R.id.ivAppIcon)

        adapter.onBindViewHolder(holder, 0)
        adapter.onBindViewHolder(holder, 1)
        gateA.complete(iconA)

        assertNotSame(iconA, shownBitmap(iconView))
        gateB.complete(null)
    }

    @Test
    fun `the icon that matches the row's current app is shown when it arrives`() = runTest(UnconfinedTestDispatcher()) {
        val gateA = CompletableDeferred<Bitmap?>()
        val gateB = CompletableDeferred<Bitmap?>()
        val adapter = adapterWithGatedLoads(this, mapOf(appA.iconCacheKey to gateA, appB.iconCacheKey to gateB))
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        val iconView = holder.itemView.findViewById<ImageView>(R.id.ivAppIcon)

        adapter.onBindViewHolder(holder, 0)
        adapter.onBindViewHolder(holder, 1)
        gateA.complete(iconA)
        gateB.complete(iconB)

        assertSame(iconB, shownBitmap(iconView))
    }
}
