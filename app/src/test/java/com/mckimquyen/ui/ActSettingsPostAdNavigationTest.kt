package com.mckimquyen.ui

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ActSettingsPostAdNavigationTest {

    @After
    fun tearDown() {
        val sink = PostAdNavigation.Listener { }
        PostAdNavigation.attach(sink)
        PostAdNavigation.detach(sink)
    }

    @Test
    fun `about target left by a recreated screen opens when the new screen resumes`() {
        PostAdNavigation.dispatch(PostAdTarget.ABOUT)

        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()

        val started = shadowOf(controller.get()).nextStartedActivity
        assertEquals(ActAbout::class.java.name, started?.component?.className)
    }

    @Test
    fun `a paused screen no longer takes targets live`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        controller.pause()

        PostAdNavigation.dispatch(PostAdTarget.ABOUT)

        assertNull(shadowOf(controller.get()).nextStartedActivity)
    }
}
