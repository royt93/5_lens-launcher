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
class MaterialYouColorRolesTest {
    private fun resources(nightMode: Int): android.content.res.Resources {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val config = Configuration(context.resources.configuration).apply { uiMode = nightMode }
        return context.createConfigurationContext(config).resources
    }

    private fun assertContainerHierarchy(nightMode: Int) {
        val resources = resources(nightMode)
        val luminances = CONTAINERS.map { ColorUtils.calculateLuminance(resources.getColor(it, null)) }
        luminances.zipWithNext().forEach { (lower, higher) ->
            assertTrue("mode=$nightMode container luminances=$luminances",
                if (nightMode == Configuration.UI_MODE_NIGHT_YES) lower <= higher else lower >= higher)
        }
    }

    @Test fun testLightModeContainerHierarchy() = assertContainerHierarchy(Configuration.UI_MODE_NIGHT_NO)

    @Test fun testDarkModeContainerHierarchy() = assertContainerHierarchy(Configuration.UI_MODE_NIGHT_YES)

    @Test fun testContainerOnContainerContrast() {
        listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES).forEach { mode ->
            val resources = resources(mode)
            val ratio = ColorUtils.calculateContrast(resources.getColor(R.color.colorOnSecondaryContainer, null),
                resources.getColor(R.color.colorSecondaryContainer, null))
            assertTrue("mode=$mode secondary container contrast=$ratio", ratio >= MIN_TEXT_CONTRAST)
        }
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5
        val CONTAINERS = listOf(R.color.colorSurfaceContainerLowest, R.color.colorSurfaceContainerLow,
            R.color.colorSurfaceContainer, R.color.colorSurfaceContainerHigh, R.color.colorSurfaceContainerHighest)
    }
}
