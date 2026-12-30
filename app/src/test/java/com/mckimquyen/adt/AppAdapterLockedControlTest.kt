package com.mckimquyen.adt

import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import com.mckimquyen.R
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With nothing to authenticate with, a locked app still shows its unlock control and an unlocked one shows none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppAdapterLockedControlTest {

    @After
    fun tearDown() = RAppsSingleton.instance.clearAllData()

    @Test
    fun `a locked app keeps its unlock button when authentication is gone`() {
        val locked = App(label = "Mail", packageName = "com.test.locked", name = "Main", isOpened = false)
        val open = App(label = "Chat", packageName = "com.test.open", name = "Main")
        RAppsSingleton.instance.apps = arrayListOf(locked, open)
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java).apply { get().setTheme(R.style.AppTheme_NoActionBar) }.setup()
        val activity = controller.get()
        val manager = Mockito.mock(BiometricManager::class.java)
        Mockito.`when`(manager.canAuthenticate(Mockito.anyInt())).thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        Mockito.mockStatic(BiometricManager::class.java).use { managers ->
            managers.`when`<BiometricManager> { BiometricManager.from(Mockito.any()) }.thenReturn(manager)
            val adapter = AppAdapter(activity, arrayListOf(locked, open))
            fun lockButton(position: Int): Int {
                val holder = adapter.onCreateViewHolder(FrameLayout(activity), 0)
                adapter.onBindViewHolder(holder, position)
                return holder.itemView.findViewById<View>(R.id.btAppLock).visibility
            }

            assertEquals(View.VISIBLE, lockButton(0))
            assertEquals(View.GONE, lockButton(1))
        }
        controller.pause().stop().destroy()
    }
}
