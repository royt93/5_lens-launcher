package com.mckimquyen.ui.home

import android.app.Activity
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.view.View
import android.widget.TextView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class HomeQuickActionTorchStateTest {

    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val manager = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private val host = object : HomeQuickActionHost {
        override fun activity() = this@HomeQuickActionTorchStateTest.activity
        override fun searchText(): CharSequence = ""
        override fun hideSearch() {}
        override fun refreshWebSearchFallback() {}
    }

    private fun delegateWithRows(): HomeQuickActionDelegate {
        val delegate = HomeQuickActionDelegate(host)
        val fields = mapOf(
            "quickActionRow" to View(activity),
            "quickActionDivider" to View(activity),
            "tvQuickActionLabel" to TextView(activity),
            "tvQuickActionValue" to TextView(activity)
        )
        fields.forEach { (name, view) ->
            HomeQuickActionDelegate::class.java.getDeclaredField(name).apply { isAccessible = true }.set(delegate, view)
        }
        return delegate
    }

    private fun addFlashCamera(id: String) {
        val characteristics = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(characteristics).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
        shadowOf(manager).addCamera(id, characteristics)
    }

    @Test
    fun `a torch that is already on is picked up so the next tap turns it off`() {
        addFlashCamera("0")
        manager.setTorchMode("0", true)
        val delegate = delegateWithRows()

        delegate.onTorchStateChanged("0", true)
        delegate.performFlashlightToggle()

        assertFalse("one tap must switch the torch off", shadowOf(manager).getTorchMode("0"))
    }

    @Test
    fun `the state follows a torch switched by someone else`() {
        addFlashCamera("0")
        val delegate = HomeQuickActionDelegate(host)

        delegate.onTorchStateChanged("0", true)
        assertTrue(delegate.isFlashlightOn)
        delegate.onTorchStateChanged("0", false)
        assertFalse(delegate.isFlashlightOn)
    }

    @Test
    fun `a camera without the torch does not change the state`() {
        addFlashCamera("0")
        val delegate = HomeQuickActionDelegate(host)

        delegate.onTorchStateChanged("1", true)

        assertFalse(delegate.isFlashlightOn)
    }
}
