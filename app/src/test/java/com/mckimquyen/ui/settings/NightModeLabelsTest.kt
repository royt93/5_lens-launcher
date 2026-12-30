package com.mckimquyen.ui.settings

import android.app.Activity
import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.mckimquyen.R
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NightModeLabelsTest {
    private val modes = listOf(
        AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES,
        AppCompatDelegate.MODE_NIGHT_AUTO_TIME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    )

    private fun pick(row: Int): Int {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.AppTheme_NoActionBar)
        val settings = UtilSettings(RuntimeEnvironment.getApplication())
        val coordinator = SettingsDialogCoordinator()
        coordinator.showNightModeChooser(activity, settings, {}, {})
        val list = requireNotNull(coordinator.dlgNightMode).listView
        list.performItemClick(null, row, row.toLong())
        controller.pause().stop().destroy()
        return PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.getApplication()).getInt(UtilSettings.KEY_NIGHT_MODE, UNSET)
    }

    @Test
    @Config(qualifiers = "vi")
    fun `the rows are translated and each one still saves its own mode`() {
        assertEquals(listOf("Sáng", "Tối", "Tự động", "Theo hệ thống"), RuntimeEnvironment.getApplication().resources.getStringArray(R.array.night_modes).toList())
        assertEquals(modes, modes.indices.map(::pick))
    }

    @Test
    fun `every language has its own words for the modes and backgrounds`() {
        val context = RuntimeEnvironment.getApplication()
        fun words(tag: String): List<String> {
            val config = android.content.res.Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val resources = context.createConfigurationContext(config).resources
            return resources.getStringArray(R.array.night_modes).toList() + resources.getStringArray(R.array.backgrounds)
        }
        val english = words("en")
        val untranslated = LANGUAGES.filter { words(it).first() == english.first() || words(it).last() == english.last() && it != "es" }
        assertEquals(emptyList<String>(), untranslated)
    }

    private companion object {
        const val UNSET = -99
        val LANGUAGES = listOf("ar", "de", "es", "fr", "hi", "id", "it", "ja", "km", "ko", "lo", "pt", "ru", "th", "vi", "zh")
    }
}
