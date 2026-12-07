package com.mckimquyen.testing

import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/**
 * TEST-008: LensPhysicsPolicy.shouldReduceLensMotion is true at thermal status >= MODERATE, so a warm
 * device switches the lens effects off and motion assertions fail (26/26 at status 2, 0/26 at status 0).
 * Pins the framework thermal status to NONE around each test and always unlocks it afterwards. Only the
 * framework value is overridden; hardware throttling is untouched. A killed process leaves the lock
 * behind, so external runners must run `cmd thermalservice reset` in their cleanup.
 */
class ThermalNormalRule : ExternalResource() {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    override fun before() {
        shell("cmd thermalservice override-status $STATUS_NONE")
        val deadline = SystemClock.uptimeMillis() + SETTLE_TIMEOUT_MS
        while (currentStatus() != PowerManager.THERMAL_STATUS_NONE && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(SETTLE_POLL_MS)
        }
        check(currentStatus() == PowerManager.THERMAL_STATUS_NONE) { "Could not pin thermal status to NONE" }
    }

    override fun after() {
        shell("cmd thermalservice reset")
    }

    private fun currentStatus(): Int =
        instrumentation.targetContext.getSystemService(PowerManager::class.java).currentThermalStatus

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    private companion object {
        const val STATUS_NONE = 0
        const val SETTLE_TIMEOUT_MS = 3_000L
        const val SETTLE_POLL_MS = 50L
    }
}
