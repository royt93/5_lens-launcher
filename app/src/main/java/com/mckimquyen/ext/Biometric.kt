package com.mckimquyen.ext

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.mckimquyen.R

object Biometric {
    // WEAK, not STRONG: STRONG together with DEVICE_CREDENTIAL is not supported on API 28 and 29.
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /**
     * Whether an app can be locked or unlocked: a biometric or the device screen lock. The screen lock counts so that an app locked
     * while a fingerprint was enrolled stays reachable after the fingerprint is gone.
     *
     * @param c Context
     * @return true if the user can be authenticated, false otherwise
     */
    fun isHaveBiometric(
        c: Context
    ): Boolean {
        val biometricManager = BiometricManager.from(c)
        return biometricManager.canAuthenticate(ALLOWED_AUTHENTICATORS) ==
                BiometricManager.BIOMETRIC_SUCCESS
    }

    fun toggleLockApp(
        a: AppCompatActivity,
        appName: String,
        packageName: String,
        isAppLock: Boolean,
        onAuthenticationSucceeded: ((String, Boolean) -> Unit),
    ) {
        val description = a.getString(if (isAppLock) R.string.lock_app_question else R.string.unlock_app_question, appName)

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(a.getString(R.string.verify_your_identity))
            .setDescription(description)
            // No negative button: the system refuses one when the screen lock is allowed.
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS).build()
        instanceOfBiometricPrompt(
            activity = a,
            packageName = packageName,
            isAppLock = isAppLock,
            onAuthenticationSucceeded = onAuthenticationSucceeded,
        ).authenticate(
            promptInfo
        )

    }

    private fun instanceOfBiometricPrompt(
        activity: AppCompatActivity,
        packageName: String,
        isAppLock: Boolean,
        onAuthenticationSucceeded: ((String, Boolean) -> Unit),
    ): BiometricPrompt {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                Log.d("BiometricPrompt", "onAuthenticationError $errorCode $errString")

                // Show error toast to user (skip for user cancellation)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    val errorMessage = activity.getString(
                        R.string.biometric_error_generic,
                        errString
                    )
                    Toast.makeText(activity, errorMessage, Toast.LENGTH_SHORT).show()
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Log.d("BiometricPrompt", "onAuthenticationFailed")

                // Show failed toast to user
                val failedMessage = activity.getString(R.string.biometric_error_authentication_failed)
                Toast.makeText(activity, failedMessage, Toast.LENGTH_SHORT).show()
            }

            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                if (isAppLock) {
                    onAuthenticationSucceeded.invoke(packageName, false)
                } else {
                    onAuthenticationSucceeded.invoke(packageName, true)
                }
            }
        }
        return BiometricPrompt(activity, executor, callback)
    }
}
