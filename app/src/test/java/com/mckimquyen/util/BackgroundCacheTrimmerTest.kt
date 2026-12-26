package com.mckimquyen.util

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundCacheTrimmerTest {
    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun theCacheIsCutBackOnlyWhenTheProcessStops() {
        val trims = ArrayList<Float>()
        val owner = Owner()
        owner.registry.addObserver(BackgroundCacheTrimmer { trims += it })
        owner.registry.currentState = Lifecycle.State.STARTED
        assertTrue("starting trims nothing", trims.isEmpty())
        owner.registry.currentState = Lifecycle.State.CREATED
        assertEquals(listOf(BackgroundCacheTrimmer.BACKGROUND_TRIM_FRACTION), trims)
    }

    @Test
    fun theKeptShareIsPartialSoAnEmptiedLauncherIsNotLeftBlank() {
        val fraction = BackgroundCacheTrimmer.BACKGROUND_TRIM_FRACTION
        assertTrue("some icons stay", fraction > 0f)
        assertTrue("some memory is released", fraction < 1f)
    }

    @Test
    fun theDefaultTrimmerReallyShrinksTheIconCache() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        BitmapCache.init(context)
        BitmapCache.clear()
        val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        repeat(20) { BitmapCache.put("trim#$it", bitmap) }
        val before = BitmapCache.sizeKb()
        BackgroundCacheTrimmer().onStop(Owner())
        val after = BitmapCache.sizeKb()
        assertTrue("cache had content ($before KB)", before > 0)
        assertTrue("trim removed entries: $before -> $after", after < before)
        assertTrue("trim kept some: $after", after > 0)
        BitmapCache.clear()
    }
}
