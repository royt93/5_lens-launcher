package com.mckimquyen.adt

import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppAdapterLockedLaunchTest {

    @After
    fun tearDown() = RAppsSingleton.instance.clearAllData()

    @Test
    fun `tapping a locked app in the list asks for authentication`() {
        val locked = App(label = "Mail", packageName = "com.test.locked", name = "Main", isOpened = false)
        RAppsSingleton.instance.apps = arrayListOf(locked)
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java).apply { get().setTheme(R.style.AppTheme_NoActionBar) }.setup()
        val activity = controller.get()
        val adapter = AppAdapter(activity, arrayListOf(locked))
        val holder = adapter.onCreateViewHolder(FrameLayout(activity), 0)
        adapter.onBindViewHolder(holder, 0)

        Mockito.mockConstruction(BiometricPrompt::class.java).use { prompts ->
            holder.itemView.performClick()

            assertEquals("the tap must open the prompt, not do nothing", 1, prompts.constructed().size)
            Mockito.verify(prompts.constructed().single()).authenticate(Mockito.any(BiometricPrompt.PromptInfo::class.java))
        }
        controller.pause().stop().destroy()
    }
}
