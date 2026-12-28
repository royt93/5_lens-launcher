package com.mckimquyen.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.mckimquyen.feature.vip.ActVipManagement
import com.mckimquyen.ui.ActAbout

/**
 * ARCH-001: Intent creation and resolution helper for Settings.
 */
object SettingsIntentHelper {

    const val FEEDBACK_EMAIL_1 = "roy.mobile.dev@gmail.com"
    const val FEEDBACK_EMAIL_2 = "20testersforclosedtesting@googlegroups.com"
    const val FEEDBACK_SUBJECT = "Feedback on Fisheye Launcher App"

    val FEEDBACK_BODY: String = """
        Hello,

        I hope this message finds you well. Below are my feedback and suggestions regarding the Fisheye Launcher app:

        [Insert your feedback here]

        Thank you for your attention and support.

        Best regards,
        [Your Name]
    """.trimIndent()

    /**
     * Opens [intent] only if some app handles it. Returns false when none does, or when the handler refuses or vanishes between the check and the start
     * (ActivityNotFoundException, SecurityException); the caller says so to the user. Feedback used to do nothing at all when no mail app existed.
     */
    @JvmStatic
    fun startIfResolvable(activity: android.app.Activity, intent: Intent): Boolean {
        if (intent.resolveActivity(activity.packageManager) == null) return false
        return try {
            activity.startActivity(intent)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Same contract as [startIfResolvable] for a plain [Context] (settings rows, a link in a screen without its own Activity type).
     * CORE-010: two callers used to call startActivity bare; a phone without a settings or browser handler, or one that refuses, crashed the app.
     */
    @JvmStatic
    fun startSafely(context: Context, intent: Intent): Boolean {
        if (intent.resolveActivity(context.packageManager) == null) return false
        return try {
            context.startActivity(intent)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** A document picker can be missing (DocumentsUI disabled); launching it then throws instead of resolving to nothing. */
    @JvmStatic
    fun launchPickerSafely(launch: Runnable, onUnavailable: Runnable) {
        try {
            launch.run()
        } catch (_: android.content.ActivityNotFoundException) {
            onUnavailable.run()
        }
    }

    @JvmStatic
    fun createFeedbackEmailIntent(): Intent {
        return Intent(Intent.ACTION_SENDTO).apply {
            data = "mailto:".toUri()
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL_1, FEEDBACK_EMAIL_2))
            putExtra(Intent.EXTRA_SUBJECT, FEEDBACK_SUBJECT)
            putExtra(Intent.EXTRA_TEXT, FEEDBACK_BODY)
        }
    }

    @JvmStatic
    fun createHomeLauncherIntent(): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    @JvmStatic
    fun createWallpaperPickerChooserIntent(title: CharSequence): Intent {
        val wallpaperIntent = Intent(Intent.ACTION_SET_WALLPAPER)
        return Intent.createChooser(wallpaperIntent, title)
    }

    @JvmStatic
    fun createAboutIntent(context: Context): Intent {
        return Intent(context, ActAbout::class.java)
    }

    @JvmStatic
    fun createVipIntent(context: Context): Intent {
        return Intent(context, ActVipManagement::class.java)
    }
}
