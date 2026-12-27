package com.mckimquyen.ui

import android.app.Application
import android.content.Context
import android.view.View
import com.mckimquyen.util.UtilSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FrmLensOffStepValuesTest {
    private companion object {
        const val OFF_STEP_DISTORTION = 2.55f
        const val OFF_STEP_SCALE = 1.55f
        const val OFF_STEP_ANIMATION_MS = 155L
        const val OFF_STEP_ICON_SIZE = 20.4f
        const val WIDTH_PX = 1_080
        const val HEIGHT_PX = 1_920
    }

    @Test
    fun openingSettingsWithOffStepSavedValuesDoesNotCrash() {
        val context = RuntimeEnvironment.getApplication()
        val us = UtilSettings(context)
        us.saveDistortionFactor(null, OFF_STEP_DISTORTION)
        us.save(UtilSettings.KEY_SCALE_FACTOR, OFF_STEP_SCALE)
        us.save(UtilSettings.KEY_ANIMATION_TIME, OFF_STEP_ANIMATION_MS)
        us.saveIconSize(null, OFF_STEP_ICON_SIZE)
        // positive control: the stored values really are off-step
        assertEquals(OFF_STEP_DISTORTION, us.getDistortionFactor(null), 0f)

        val controller = Robolectric.buildActivity(ActSettings::class.java).setup()
        ShadowLooper.idleMainLooper()
        val root = controller.get().window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(HEIGHT_PX, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, WIDTH_PX, HEIGHT_PX)
        controller.pause().stop().destroy()
    }
}
