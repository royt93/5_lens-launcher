package com.mckimquyen.ui

import android.widget.ImageView
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w360dp-h720dp-port-mdpi")
class ActAboutRotationTest {

    @Test
    fun `the header icon takes the wide screen margin after a rotation`() {
        val controller = Robolectric.buildActivity(ActAbout::class.java).create()
        val about = controller.get()
        val icon = about.findViewById<ImageView>(R.id.backdrop)
        assertEquals(16, icon.paddingLeft)

        rotateForTest("+w720dp-h360dp-land")
        about.onConfigurationChanged(about.resources.configuration)

        assertEquals(32, icon.paddingLeft)
        assertEquals(32, icon.paddingTop)
    }
}
