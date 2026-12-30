package com.mckimquyen.app

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import androidx.lifecycle.LifecycleOwner
import com.mckimquyen.util.BackgroundCacheTrimmer
import com.mckimquyen.util.BitmapCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = RApplication::class)
class BackgroundIconCacheTest {
    private val application get() = RuntimeEnvironment.getApplication()

    @Before
    fun fill() {
        BitmapCache.clear()
        repeat(ICONS) { BitmapCache.put("icon-$it", Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)) }
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun kept() = (0 until ICONS).count { BitmapCache.get("icon-$it") != null }

    @Test
    fun `leaving the launcher drops the icon cache once, not twice`() {
        application.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        BackgroundCacheTrimmer().onStop(Mockito.mock(LifecycleOwner::class.java))

        assertEquals("half of the icons stay ready for the return", ICONS / 2, kept())
    }

    @Test
    fun `real memory pressure still trims on its own`() {
        application.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals(ICONS / 2, kept())
        application.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        assertEquals(0, kept())
    }

    private companion object {
        const val ICONS = 40
    }
}
