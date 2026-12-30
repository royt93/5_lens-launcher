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

    private fun ActSettings.finishAdNavigation(target: PostAdTarget) {
        ActSettings::class.java.getDeclaredMethod("finishAdNavigation", PostAdTarget::class.java)
            .apply { isAccessible = true }.invoke(this, target)
    }

    @Test
    fun `callback of a recreated screen leaves the target for the next screen`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        val old = controller.get()
        controller.pause().stop().destroy()

        old.finishAdNavigation(PostAdTarget.ABOUT)

        val sink = PostAdNavigation.Listener { }
        assertEquals(PostAdTarget.ABOUT, PostAdNavigation.attach(sink))
    }

    @Test
    fun `callback of a screen that is finishing drops the target`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        val old = controller.get()
        controller.pause()
        old.finish()

        old.finishAdNavigation(PostAdTarget.ABOUT)

        val sink = PostAdNavigation.Listener { }
        assertNull(PostAdNavigation.attach(sink))
    }

    @Test
    fun `a paused screen no longer takes targets live`() {
        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        controller.pause()

        PostAdNavigation.dispatch(PostAdTarget.ABOUT)

        assertNull(shadowOf(controller.get()).nextStartedActivity)
    }
}
