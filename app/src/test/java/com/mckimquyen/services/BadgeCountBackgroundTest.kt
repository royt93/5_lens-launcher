package com.mckimquyen.services

import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.core.content.ContextCompat
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A badge wakes a stopped app: the process must be held until the count is stored. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BadgeCountBackgroundTest {
    private val context = RuntimeEnvironment.getApplication()
    private val receiver = BadgeCountReceiver()

    @After
    fun tearDown() {
        context.unregisterReceiver(receiver)
        RAppsSingleton.instance.clearAllData()
    }

    @Test
    fun `another slow write does not hold the broadcast`() {
        AppDatabase.init(context)
        RAppsSingleton.instance.apps = arrayListOf(App(label = "Mail", packageName = "com.badge.mail", name = "Main"))
        val pending = com.mckimquyen.model.AppPersistent::class.java.getDeclaredField("pendingWrites")
            .apply { isAccessible = true }.get(null)
        @Suppress("UNCHECKED_CAST")
        val jobs = pending as MutableSet<kotlinx.coroutines.Job>
        val stuck = kotlinx.coroutines.Job()
        jobs.add(stuck)
        try {
            val result = send(3)
            assertTrue("the badge is written, so the broadcast is over", result.future.isDone)
        } finally {
            jobs.remove(stuck)
            stuck.complete()
        }
    }

    private fun send(count: Int): org.robolectric.shadows.ShadowBroadcastPendingResult {
        ContextCompat.registerReceiver(context, receiver, IntentFilter(BadgeCountReceiver.ACTION_BADGE_COUNT_UPDATE), ContextCompat.RECEIVER_EXPORTED)
        context.sendBroadcast(
            Intent(BadgeCountReceiver.ACTION_BADGE_COUNT_UPDATE)
                .putExtra(BadgeCountReceiver.EXTRA_PACKAGE_NAME, "com.badge.mail")
                .putExtra(BadgeCountReceiver.EXTRA_COUNT, count)
        )
        shadowOf(Looper.getMainLooper()).idle()
        val result = shadowOf(shadowOf(receiver).originalPendingResult)
        val deadline = System.currentTimeMillis() + 3_000
        while (!result.future.isDone && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return result
    }

    @Test
    fun `the broadcast stays open until the badge is written`() {
        AppDatabase.init(context)
        RAppsSingleton.instance.apps = arrayListOf(App(label = "Mail", packageName = "com.badge.mail", name = "Main"))
        ContextCompat.registerReceiver(context, receiver, IntentFilter(BadgeCountReceiver.ACTION_BADGE_COUNT_UPDATE), ContextCompat.RECEIVER_EXPORTED)

        context.sendBroadcast(
            Intent(BadgeCountReceiver.ACTION_BADGE_COUNT_UPDATE)
                .putExtra(BadgeCountReceiver.EXTRA_PACKAGE_NAME, "com.badge.mail")
                .putExtra(BadgeCountReceiver.EXTRA_COUNT, 7)
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("the receiver must keep the process alive", shadowOf(receiver).wentAsync())
        val result = shadowOf(shadowOf(receiver).originalPendingResult)
        val deadline = System.currentTimeMillis() + 5_000
        while (!result.future.isDone && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("and let go once it is done", result.future.isDone)
        val stored = runBlocking { AppDatabase.getInstance().appPersistentDao().getAllRows() }
            .first { it.identifier.startsWith("com.badge.mail") }
        assertEquals(7, stored.notificationCount)
    }
}
