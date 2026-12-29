package com.mckimquyen.res

import android.content.res.Configuration
import com.mckimquyen.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * The label of the battery toggle is set as plain text, never passed to String.format, so a doubled percent sign reaches the screen as two signs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BatteryToggleLabelTest {
    private companion object {
        const val DOUBLED_PERCENT = "%%"
        val LOCALES_WITH_THE_SIGN = listOf("fr", "es", "hi", "it", "in", "ko", "pt")
    }

    private fun label(language: String): String {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        return app.createConfigurationContext(config).getString(R.string.setting_quick_action_battery)
    }

    @Test
    fun theDefaultLabelHasASinglePercentSign() {
        assertFalse(label("en"), label("en").contains(DOUBLED_PERCENT))
    }

    @Test
    fun noTranslationShowsADoubledPercentSign() {
        LOCALES_WITH_THE_SIGN.forEach { language ->
            assertFalse("$language: ${label(language)}", label(language).contains(DOUBLED_PERCENT))
        }
    }

    @Test
    fun everyTranslationKeepsItsSingleSign() {
        LOCALES_WITH_THE_SIGN.forEach { language ->
            assertEquals("$language must keep exactly one percent sign", 1, label(language).count { it == '%' })
        }
    }

    @Test
    fun theLabelIsStillShownAsPlainText() {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        val layout = sequenceOf(File(wd, "src/main/res/layout/frm_settings.xml"), File(wd, "app/src/main/res/layout/frm_settings.xml")).first { it.isFile }.readText()
        assertFalse(
            "if the label starts going through String.format, the doubled sign becomes right again and the single one breaks",
            Regex("setting_quick_action_battery[^\\n]*format", RegexOption.IGNORE_CASE).containsMatchIn(layout)
        )
    }
}
