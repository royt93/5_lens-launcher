package com.mckimquyen.testing

import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.util.LensPhysicsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class ThermalNormalRuleTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { String(it.readBytes()) }

    private fun status() = context.getSystemService(PowerManager::class.java).currentThermalStatus

    @Test
    fun aHotDeviceLooksNormalInsideTheRuleAndIsUnlockedAfterwards() {
        shell("cmd thermalservice override-status 2")
        var insideStatus = -1
        var insideReducesMotion = true
        try {
            assertEquals("setup: forced hot", PowerManager.THERMAL_STATUS_MODERATE, status())
            assertTrue("setup: hot device reduces lens motion", LensPhysicsPolicy.shouldReduceLensMotion(context))
            ThermalNormalRule().apply(object : Statement() {
                override fun evaluate() {
                    insideStatus = status()
                    insideReducesMotion = LensPhysicsPolicy.shouldReduceLensMotion(context)
                }
            }, Description.createTestDescription(javaClass, "inside")).evaluate()
            assertEquals(PowerManager.THERMAL_STATUS_NONE, insideStatus)
            assertFalse("lens motion must be allowed inside the rule", insideReducesMotion)
            assertTrue("rule must unlock the override", shell("dumpsys thermalservice").contains("IsStatusOverride: false"))
        } finally {
            shell("cmd thermalservice reset")
        }
    }

    @Test
    fun theRuleUnlocksEvenWhenTheTestBodyThrows() {
        try {
            ThermalNormalRule().apply(object : Statement() {
                override fun evaluate() = throw IllegalStateException("boom")
            }, Description.createTestDescription(javaClass, "throws")).evaluate()
        } catch (expected: IllegalStateException) {
            assertEquals("boom", expected.message)
        } finally {
            val unlocked = shell("dumpsys thermalservice").contains("IsStatusOverride: false")
            shell("cmd thermalservice reset")
            assertTrue("override must be released after a throwing body", unlocked)
        }
    }
}
