package com.mckimquyen.util

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Android 17 limits a process by the RAM it holds, and `onTrimMemory` is only a hint from the system. When the whole process
 * stops (ProcessLifecycleOwner waits a moment after the last activity stops, so a rotation does not trigger it) the icon cache
 * is cut back. A launcher is left and re-entered all the time, so it keeps part of the cache instead of clearing it: the icons
 * most recently used stay and the rest reload on demand.
 */
class BackgroundCacheTrimmer(private val trim: (Float) -> Unit) : DefaultLifecycleObserver {

    constructor() : this({ fraction -> BitmapCache.trimToFraction(fraction) })

    override fun onStop(owner: LifecycleOwner) {
        trim(BACKGROUND_TRIM_FRACTION)
    }

    companion object {
        const val BACKGROUND_TRIM_FRACTION = 0.5f
    }
}
