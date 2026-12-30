package com.mckimquyen.feature.vip

import android.os.Looper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActVipDialogLifecycleTest {

    @Test
    fun `a message on the VIP screen closes with the screen`() {
        val controller = Robolectric.buildActivity(ActVipManagement::class.java).setup()
        ActVipManagement::class.java.getDeclaredMethod("showMaterialDialog", String::class.java, String::class.java, Integer::class.java)
            .apply { isAccessible = true }.invoke(controller.get(), "Title", "Message", null)
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue("positive control: it is showing", dialog.isShowing)

        controller.pause().stop().destroy()

        assertFalse(dialog.isShowing)
    }
}
