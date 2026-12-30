package com.mckimquyen.ui

import android.os.SystemClock

enum class PostAdTarget { HOME, ABOUT }

const val POST_AD_PENDING_TTL_MS = 30_000L

/**
 * Hands the screen change that follows an interstitial to whichever ActSettings is live when the ad closes.
 * The activity that asked for the ad can be recreated meanwhile (night mode, font scale), and its callback must not touch it.
 */
object PostAdNavigation {
    fun interface Listener {
        fun onTarget(target: PostAdTarget)
    }

    private var listener: Listener? = null
    private var pending: PostAdTarget? = null
    private var pendingAtMs = 0L

    @JvmOverloads
    fun dispatch(target: PostAdTarget, nowMs: Long = SystemClock.elapsedRealtime()) {
        val live = synchronized(this) {
            listener ?: run {
                pending = target
                pendingAtMs = nowMs
                null
            }
        }
        live?.onTarget(target)
    }

    /** Registers the live screen and returns a target that was waiting for it, unless it went stale. */
    @Synchronized
    @JvmOverloads
    fun attach(newListener: Listener, nowMs: Long = SystemClock.elapsedRealtime()): PostAdTarget? {
        listener = newListener
        val waiting = pending
        pending = null
        return if (waiting != null && nowMs - pendingAtMs < POST_AD_PENDING_TTL_MS) waiting else null
    }

    @Synchronized
    fun detach(oldListener: Listener) {
        if (listener === oldListener) listener = null
    }
}
