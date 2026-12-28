package com.mckimquyen.views

import android.app.Activity
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.BitmapCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** PERF-002: a cell whose icon was evicted from the cache is reloaded in the background instead of staying blank. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LensViewIconReloadTest {
    private companion object {
        const val SIZE_PX = 600
        const val WAIT_MS = 5_000L
        const val STEP_MS = 20L
        const val POLL_MS = 10L
        const val INSTALLED_KEY = "reload#installed"
        const val MISSING_KEY = "reload#missing"
        const val FRAMES_AFTER_FAILURE = 10
    }

    private lateinit var view: LensView

    @Before
    fun setUp() {
        BitmapCache.init(RuntimeEnvironment.getApplication())
        BitmapCache.clear()
    }

    @After
    fun tearDown() = BitmapCache.clear()

    private fun show(vararg apps: App) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = LensView(activity).apply {
            setPackageManager(activity.packageManager)
            setApps(ArrayList(apps.toList()))
            layoutParams = FrameLayout.LayoutParams(SIZE_PX, SIZE_PX)
            activity.setContentView(this)
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
        view.draw(Canvas())
    }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + WAIT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
            if (condition()) return true
            Thread.sleep(POLL_MS)
        }
        return condition()
    }

    private fun installWithIcon(name: String): String {
        val info = android.content.pm.PackageInfo().apply {
            packageName = name
            applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = name; this.name = name }
        }
        val pm = RuntimeEnvironment.getApplication().packageManager
        shadowOf(pm).installPackage(info)
        shadowOf(pm).setApplicationIcon(name, android.graphics.drawable.ColorDrawable(android.graphics.Color.RED).apply { setBounds(0, 0, 32, 32) })
        return name
    }

    @Test
    fun anEvictedIconIsLoadedBackIntoTheCacheUnderItsOwnKey() {
        assertNull("positive control: the cache starts empty", RAppsSingleton.instance.getAppIcon(INSTALLED_KEY))
        show(App(id = 0, packageName = installWithIcon("com.reload.installed"), name = "Main", label = "Me", iconCacheKey = INSTALLED_KEY))
        assertTrue("the icon came back", waitUntil { RAppsSingleton.instance.getAppIcon(INSTALLED_KEY) != null })
    }

    @Test
    fun anAppThatCannotBeLoadedStaysBlankWithoutCrashingAndIsNotReloadedOnEveryFrame() {
        show(App(id = 0, packageName = "com.not.installed", name = "Main", label = "Ghost", iconCacheKey = MISSING_KEY))
        assertTrue("positive control: a request was made and finished (nothing stays in flight)", waitUntil {
            view.draw(Canvas())
            RAppsSingleton.instance.getAppIcon(MISSING_KEY) == null
        })
        val attempts = view.iconReloadAttemptsForTest
        assertTrue("positive control: it was tried at least once", attempts >= 1)
        repeat(FRAMES_AFTER_FAILURE) {
            view.draw(Canvas())
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
        }
        assertEquals("a failed icon is not reloaded on every frame", attempts, view.iconReloadAttemptsForTest)
        assertNull(RAppsSingleton.instance.getAppIcon(MISSING_KEY))
    }

    @Test
    fun aFreshAppListGivesAFailedIconAnotherAttempt() {
        val ghost = App(id = 0, packageName = "com.not.installed", name = "Main", label = "Ghost", iconCacheKey = MISSING_KEY)
        show(ghost)
        assertTrue("positive control: the first load failed", waitUntil { view.draw(Canvas()); view.iconReloadFailuresForTest == 1 })
        val attempts = view.iconReloadAttemptsForTest
        view.setApps(ArrayList(listOf(ghost)))
        assertTrue("another attempt after setApps", waitUntil { view.draw(Canvas()); view.iconReloadAttemptsForTest > attempts })
    }
}
