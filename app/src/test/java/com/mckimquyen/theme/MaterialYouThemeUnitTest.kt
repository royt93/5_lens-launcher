package com.mckimquyen.theme

import android.app.Application
import android.content.res.Configuration
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.mckimquyen.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MaterialYouThemeUnitTest {
    private fun assertContrast(nightMode: Int, backgrounds: List<Int>) {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val config = Configuration(context.resources.configuration).apply { uiMode = nightMode }
        val resources = context.createConfigurationContext(config).resources
        backgrounds.forEach { background ->
            val foreground = if (background == R.color.colorPrimary) R.color.colorOnPrimary else R.color.colorOnSurface
            val ratio = ColorUtils.calculateContrast(resources.getColor(foreground, null), resources.getColor(background, null))
            assertTrue("mode=$nightMode ${resources.getResourceEntryName(background)} contrast=$ratio", ratio >= MIN_TEXT_CONTRAST)
        }
    }

    @Test fun testLightModeTokensContrast() = assertContrast(Configuration.UI_MODE_NIGHT_NO, TEXT_BACKGROUNDS)

    @Test fun testDarkModeTokensContrast() = assertContrast(Configuration.UI_MODE_NIGHT_YES, TEXT_BACKGROUNDS)

    @Test fun testPopupContrastWithOnSurface() {
        listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES).forEach {
            assertContrast(it, listOf(R.color.colorSurfaceContainerLow))
        }
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5
        val TEXT_BACKGROUNDS = listOf(R.color.colorPrimary, R.color.colorSurface, R.color.colorSurfaceContainer, R.color.colorSurfaceContainerHigh)
    }
}
