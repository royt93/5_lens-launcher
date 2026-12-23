package com.mckimquyen.ext

import android.os.SystemClock

const val AD_IN_FLIGHT_MAX_HOLD_MS = 60_000L

/** Lets one ad request through until its callback releases it; the hold expires so a lost callback cannot lock the button. */
class InFlightGate @JvmOverloads constructor(
    private val maxHoldMs: Long = AD_IN_FLIGHT_MAX_HOLD_MS,
    private val clock: () -> Long = SystemClock::elapsedRealtime
) {
    private var heldSince: Long? = null

    fun tryAcquire(): Boolean {
        val now = clock()
        val since = heldSince
        if (since != null && now - since < maxHoldMs) return false
        heldSince = now
        return true
    }

    fun release() {
        heldSince = null
    }
}
