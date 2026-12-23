package com.mckimquyen.ext

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InFlightGateTest {
    private var now = START
    private val gate = InFlightGate(maxHoldMs = HOLD) { now }

    @Test
    fun `the first request is let through`() {
        assertTrue(gate.tryAcquire())
    }

    @Test
    fun `a second request while the first is pending is refused however late it comes`() {
        assertTrue(gate.tryAcquire())
        now += HOLD - 1
        assertFalse(gate.tryAcquire())
    }

    @Test
    fun `release lets the next request through`() {
        assertTrue(gate.tryAcquire())
        gate.release()
        assertTrue(gate.tryAcquire())
    }

    @Test
    fun `a callback that never comes back frees the gate after the hold time`() {
        assertTrue(gate.tryAcquire())
        now += HOLD
        assertTrue(gate.tryAcquire())
    }

    @Test
    fun `releasing a gate that is not held does nothing`() {
        gate.release()
        assertTrue(gate.tryAcquire())
        assertFalse(gate.tryAcquire())
    }

    private companion object {
        const val START = 1_000L
        const val HOLD = 5_000L
    }
}
