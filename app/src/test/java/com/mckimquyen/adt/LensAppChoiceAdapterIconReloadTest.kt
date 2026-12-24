package com.mckimquyen.adt

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.ContextThemeWrapper
import android.widget.CheckedTextView
import android.widget.FrameLayout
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
class LensAppChoiceAdapterIconReloadTest {
    private val context: Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext<Context>(), R.style.AppTheme)
    private val appA = App(label = "A", packageName = "pkg.a", name = "Main", iconCacheKey = "pkg.a/Main#1#none")
    private val appB = App(label = "B", packageName = "pkg.b", name = "Main", iconCacheKey = "pkg.b/Main#1#none")
    private val iconA = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private val iconB = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)

    private fun shown(row: CheckedTextView): Bitmap? =
        (row.compoundDrawablesRelative[0] as? BitmapDrawable)?.bitmap

    private fun adapter(scope: TestScope, gates: Map<String, CompletableDeferred<Bitmap?>>): LensAppChoiceAdapter {
        val adapter = LensAppChoiceAdapter(context, listOf(appA, appB))
        adapter.iconReloader = AppIconReloader(scope, { _: Application, app: App -> gates.getValue(app.iconCacheKey).await() }) { _, _ -> }
        return adapter
    }

    @Test
    fun `a row with no cached icon shows the real icon once it reloads`() = runTest(UnconfinedTestDispatcher()) {
        val gateA = CompletableDeferred<Bitmap?>()
        val adapter = adapter(this, mapOf(appA.iconCacheKey to gateA))

        val row = adapter.getView(0, null, FrameLayout(context)) as CheckedTextView
        assertNotSame(iconA, shown(row))
        gateA.complete(iconA)

        assertSame(iconA, shown(row))
    }

    @Test
    fun `a late icon never lands on a recycled row now showing another app`() = runTest(UnconfinedTestDispatcher()) {
        val gateA = CompletableDeferred<Bitmap?>()
        val gateB = CompletableDeferred<Bitmap?>()
        val adapter = adapter(this, mapOf(appA.iconCacheKey to gateA, appB.iconCacheKey to gateB))

        val row = adapter.getView(0, null, FrameLayout(context)) as CheckedTextView
        adapter.getView(1, row, FrameLayout(context))
        gateA.complete(iconA)
        assertNotSame(iconA, shown(row))

        gateB.complete(iconB)
        assertSame(iconB, shown(row))
    }
}
