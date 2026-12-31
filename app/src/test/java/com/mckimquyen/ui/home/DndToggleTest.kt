package com.mckimquyen.ui.home

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.mckimquyen.R
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** The filter changes asynchronously, and on Android 15+ an app cannot lift Do Not Disturb that the system set. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DndToggleTest {
    private lateinit var controller: ActivityController<Activity>
    private val activity get() = controller.get()
    private val notifications get() = activity.getSystemService(NotificationManager::class.java)
    private lateinit var delegate: HomeQuickActionDelegate
    private lateinit var row: View
    private lateinit var value: TextView

    @Before
    fun setUp() {
        controller = Robolectric.buildActivity(Activity::class.java)
        activity.setTheme(R.style.AppTheme_NoActionBar)
        controller.setup()
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        shadowOf(activity.packageManager).addResolveInfoForIntent(Intent(DND_SETTINGS), ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = "com.android.settings"; name = "Modes" }
        })
        delegate = HomeQuickActionDelegate(object : HomeQuickActionHost {
            override fun activity() = this@DndToggleTest.activity
            override fun searchText(): CharSequence = "dnd"
            override fun hideSearch() {}
            override fun refreshWebSearchFallback() {}
        })
        row = View(activity)
        value = TextView(activity)
        mapOf(
            "quickActionRow" to row, "quickActionDivider" to View(activity),
            "tvQuickActionLabel" to TextView(activity), "tvQuickActionValue" to value
        ).forEach { (name, view) ->
            HomeQuickActionDelegate::class.java.getDeclaredField(name).apply { isAccessible = true }.set(delegate, view)
        }
    }

    @After
    fun tearDown() {
        delegate.onDestroy()
        controller.pause().stop().destroy()
    }

    private fun tapWhileFilterIs(filter: Int) {
        notifications.setInterruptionFilter(filter)
        delegate.updateQuickAction("dnd")
        row.performClick()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    private fun opened() = shadowOf(activity).nextStartedActivity?.action

    private fun on() = activity.getString(HomeQuickActionDelegate.onOffLabelRes(true))

    private fun off() = activity.getString(HomeQuickActionDelegate.onOffLabelRes(false))

    @Test
    fun `turning off Do Not Disturb that the system keeps on opens its settings`() {
        tapWhileFilterIs(NotificationManager.INTERRUPTION_FILTER_NONE)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)

        settle()

        assertEquals(DND_SETTINGS, opened())
        assertEquals(on(), value.text.toString())
    }

    @Test
    fun `turning it off successfully opens nothing`() {
        tapWhileFilterIs(NotificationManager.INTERRUPTION_FILTER_NONE)

        settle()

        assertNull(opened())
        assertEquals(off(), value.text.toString())
    }

    @Test
    fun `the row shows the state once a late change has landed`() {
        tapWhileFilterIs(NotificationManager.INTERRUPTION_FILTER_ALL)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        delegate.updateQuickAction("dnd")
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)

        settle()

        assertEquals(on(), value.text.toString())
    }

    @Test
    fun `leaving the search before the check opens nothing`() {
        tapWhileFilterIs(NotificationManager.INTERRUPTION_FILTER_NONE)
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)

        delegate.onSearchClosed()
        settle()

        assertNull(opened())
    }

    private companion object {
        const val DND_SETTINGS = "android.settings.ZEN_MODE_SETTINGS"
    }
}
