package com.mckimquyen.ui

import android.os.Looper
import android.view.View
import android.widget.TextView
import com.mckimquyen.R
import com.mckimquyen.app.RApplication
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.services.AppRefreshSnapshot
import com.mckimquyen.services.AppRefreshState
import com.mckimquyen.services.TaskUpdateApps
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = RApplication::class)
class AppLoadFailureTest {
    private val application get() = RuntimeEnvironment.getApplication() as RApplication
    private lateinit var controller: ActivityController<ActHome>
    private var loads = 0

    @Before
    fun setUp() {
        application.appRefreshPipeline.cancel()
        RAppsSingleton.instance.clearAllData()
        val pipeline = TaskUpdateApps(application.packageManager, application, application, debounceMillis = 0) {
            if (++loads == 1) throw android.database.sqlite.SQLiteFullException("disk full")
            AppRefreshSnapshot(listOf(App(label = "Mail", packageName = "com.test.mail", name = "Main")))
        }
        RApplication::class.java.getDeclaredField("appRefreshPipeline").apply { isAccessible = true }.set(application, pipeline)
        controller = Robolectric.buildActivity(ActHome::class.java).create().start().postCreate(null).visible()
    }

    @After
    fun tearDown() {
        controller.stop().destroy()
        RAppsSingleton.instance.clearAllData()
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        while (System.currentTimeMillis() < deadline && !condition()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(POLL_MS))
            Thread.sleep(POLL_MS)
        }
        assertTrue("timed out waiting for $what", condition())
    }

    private fun message(): TextView? = controller.get().window.decorView.findViewById(com.google.android.material.R.id.snackbar_text)

    @Test
    fun `a failed app scan says so and can be retried`() {
        application.appRefreshPipeline.execute()
        waitFor("the scan to fail") { application.appRefreshPipeline.state.value is AppRefreshState.Error }
        waitFor("a message") { message() != null }
        assertEquals(application.getString(R.string.error_too_many_apps), message()?.text.toString())

        controller.get().window.decorView.findViewById<View>(com.google.android.material.R.id.snackbar_action).performClick()

        waitFor("the second scan") { application.appRefreshPipeline.state.value is AppRefreshState.Ready }
        waitFor("the message to go") { message() == null }
        assertNull(message())
        assertEquals(2, loads)
    }

    @Test
    fun `a failed refresh over a loaded list stays quiet`() {
        RAppsSingleton.instance.apps = arrayListOf(App(label = "Mail", packageName = "com.test.mail", name = "Main"))

        application.appRefreshPipeline.execute()
        waitFor("the scan to fail") { application.appRefreshPipeline.state.value is AppRefreshState.Error }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

        assertNull(message())
    }

    private companion object {
        const val WAIT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
