package com.mckimquyen.ext

import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A locked app must stay reachable with the screen lock after the fingerprints are gone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BiometricScreenLockTest {

    @Test
    fun `a phone with only a screen lock can still unlock`() {
        val manager = Mockito.mock(BiometricManager::class.java)
        Mockito.`when`(manager.canAuthenticate(anyInt())).thenAnswer { call ->
            if (call.getArgument<Int>(0) and BiometricManager.Authenticators.DEVICE_CREDENTIAL != 0) BiometricManager.BIOMETRIC_SUCCESS
            else BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
        }
        Mockito.mockStatic(BiometricManager::class.java).use { managers ->
            managers.`when`<BiometricManager> { BiometricManager.from(Mockito.any()) }.thenReturn(manager)
            assertTrue("the unlock button must stay", Biometric.isHaveBiometric(RuntimeEnvironment.getApplication()))
        }
    }

    @Test
    fun `the prompt offers the screen lock`() {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java).apply { get().setTheme(R.style.AppTheme_NoActionBar) }.setup()
        Mockito.mockConstruction(BiometricPrompt::class.java).use { prompts ->
            Biometric.toggleLockApp(controller.get(), "Zalo", "com.zing.zalo", false) { _, _ -> }
            val info = ArgumentCaptor.forClass(BiometricPrompt.PromptInfo::class.java)
            Mockito.verify(prompts.constructed().single()).authenticate(info.capture())
            assertEquals(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                info.value.allowedAuthenticators
            )
        }
        controller.pause().stop().destroy()
    }
}
