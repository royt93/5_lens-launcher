package com.mckimquyen.ext

import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BiometricPromptTextTest {

    private fun promptText(lock: Boolean): String {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java).apply { get().setTheme(R.style.AppTheme_NoActionBar) }.setup()
        return Mockito.mockConstruction(BiometricPrompt::class.java).use { prompts ->
            Biometric.toggleLockApp(controller.get(), "Zalo", "com.zing.zalo", lock) { _, _ -> }
            val info = ArgumentCaptor.forClass(BiometricPrompt.PromptInfo::class.java)
            Mockito.verify(prompts.constructed().single()).authenticate(info.capture())
            info.value.description.toString()
        }.also { controller.pause().stop().destroy() }
    }

    @Test
    @Config(qualifiers = "vi")
    fun `the prompt speaks the app language and hides the package name`() {
        assertEquals("Khóa Zalo?", promptText(lock = true))
        assertEquals("Mở khóa Zalo?", promptText(lock = false))
    }

    @Test
    fun `the prompt in English`() {
        assertEquals("Lock Zalo?", promptText(lock = true))
        assertEquals("Unlock Zalo?", promptText(lock = false))
    }
}
