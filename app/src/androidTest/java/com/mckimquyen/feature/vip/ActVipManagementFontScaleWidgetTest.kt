package com.mckimquyen.feature.vip

import android.os.ParcelFileDescriptor
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.R
import com.mckimquyen.testing.DeviceStateGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** At 200% font every VIP action label must keep all its lines: a fixed button height clipped them on a Galaxy A50s. */
@RunWith(AndroidJUnit4::class)
class ActVipManagementFontScaleWidgetTest {
    @get:Rule
    val deviceStateGuard = DeviceStateGuard()

    private companion object {
        const val LARGE_FONT_SCALE = 2.0f
        const val FONT_SCALE_WAIT_MS = 5_000L
        const val POLL_MS = 50L
        val BUTTON_IDS = listOf(
            R.id.btnActivateVipKey, R.id.btnWatchAdVip, R.id.btnBuy30d, R.id.btnBuy90d,
            R.id.btnBuy1y, R.id.btnBuyLifetime, R.id.btnRestorePurchase
        )
    }

    private fun setSystemFontScale(scale: Float) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("settings put system font_scale $scale")
        ).use { it.readBytes() }
        val deadline = android.os.SystemClock.uptimeMillis() + FONT_SCALE_WAIT_MS
        while (instrumentation.targetContext.resources.configuration.fontScale != scale &&
            android.os.SystemClock.uptimeMillis() < deadline
        ) android.os.SystemClock.sleep(POLL_MS)
        assertEquals(scale, instrumentation.targetContext.resources.configuration.fontScale, 0f)
    }

    @Test
    fun actionLabelsAreNotClippedAtLargeFontScale() {
        setSystemFontScale(LARGE_FONT_SCALE)
        ActivityScenario.launch(ActVipManagement::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                BUTTON_IDS.forEach { id ->
                    val button = activity.findViewById<TextView>(id)
                    val textHeight = button.layout.height
                    val room = button.height - button.compoundPaddingTop - button.compoundPaddingBottom
                    assertTrue("${activity.resources.getResourceEntryName(id)} clips its text: needs $textHeight, has $room", textHeight <= room)
                }
            }
        }
    }

    @Test
    fun codeFieldHintIsFullyVisibleAtLargeFontScale() {
        setSystemFontScale(LARGE_FONT_SCALE)
        ActivityScenario.launch(ActVipManagement::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val field = activity.findViewById<TextView>(R.id.edtVipKey)
                val hintWidth = field.paint.measureText(field.hint.toString())
                val room = field.width - field.compoundPaddingLeft - field.compoundPaddingRight
                assertTrue("the code hint needs $hintWidth px but only $room px are free", hintWidth <= room)
            }
        }
    }
}
