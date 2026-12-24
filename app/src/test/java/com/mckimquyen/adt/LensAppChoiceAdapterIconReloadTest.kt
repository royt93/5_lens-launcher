package com.mckimquyen.adt

import android.app.Application
import android.content.Context
import android.database.DataSetObserver
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.ContextThemeWrapper
import android.widget.CheckedTextView
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.R
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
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

    @Before
    fun emptyCache() {
        BitmapCache.init(context)
        BitmapCache.clear()
    }

    @After
    fun clearCache() = BitmapCache.clear()

    private fun shown(row: CheckedTextView): Bitmap? =
        (row.compoundDrawablesRelative[0] as? BitmapDrawable)?.bitmap

    private fun adapter(scope: TestScope, gates: Map<String, CompletableDeferred<Bitmap?>>): LensAppChoiceAdapter {
        val adapter = LensAppChoiceAdapter(context, listOf(appA, appB))
        adapter.iconReloader = AppIconReloader(scope, { _: Application, app: App -> gates.getValue(app.iconCacheKey).await() })
        return adapter
    }

    private fun LensAppChoiceAdapter.countChanges(): IntArray {
        val counts = IntArray(1)
        registerDataSetObserver(object : DataSetObserver() {
            override fun onChanged() { counts[0]++ }
        })
        return counts
    }

    @Test
    fun `a row with no cached icon shows the real icon after it reloads and the list rebinds`() = runTest(UnconfinedTestDispatcher()) {
        val gateA = CompletableDeferred<Bitmap?>()
        val adapter = adapter(this, mapOf(appA.iconCacheKey to gateA))
        val changes = adapter.countChanges()
        val list = FrameLayout(context)

        val first = adapter.getView(0, null, list) as CheckedTextView
        assertNotSame(iconA, shown(first))
        gateA.complete(iconA)

        assertEquals(1, changes[0])
        assertSame(iconA, shown(adapter.getView(0, first, list) as CheckedTextView))
    }

    @Test
    fun `the row finally laid out for an app gets the icon although a measure pass reused another view first`() =
        runTest(UnconfinedTestDispatcher()) {
            val gateA = CompletableDeferred<Bitmap?>()
            val gateB = CompletableDeferred<Bitmap?>()
            val adapter = adapter(this, mapOf(appA.iconCacheKey to gateA, appB.iconCacheKey to gateB))
            val list = FrameLayout(context)

            val measureView = adapter.getView(0, null, list) as CheckedTextView
            adapter.getView(1, measureView, list)
            val laidOut = adapter.getView(0, null, list) as CheckedTextView
            gateA.complete(iconA)
            gateB.complete(null)

            assertSame(iconA, shown(adapter.getView(0, laidOut, list) as CheckedTextView))
        }
}
