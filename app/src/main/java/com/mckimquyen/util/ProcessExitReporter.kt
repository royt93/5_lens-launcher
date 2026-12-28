package com.mckimquyen.util

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.mckimquyen.app.ApplicationScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android 17 can kill a process that holds too much RAM. 37.0 and 37.1 report it as REASON_OTHER with "MemoryLimiter" in the
 * description, 37.2 and later as REASON_MEMORY_LIMITER. This reads the app's own exit history at start, counts each exit once
 * (a last-seen timestamp) and writes one log line per memory-limiter kill. There is no analytics or crash-reporting SDK in the
 * app, so logcat is the only sink.
 */
object ProcessExitReporter {
    const val PREFS_NAME = "process_exit_state"
    const val REASON_OTHER = 13
    const val REASON_MEMORY_LIMITER = 17

    private const val TAG = "ProcessExitReporter"
    private const val KEY_LAST_SEEN_MS = "last_seen_ms"
    private const val MEMORY_LIMITER_DESCRIPTION = "MemoryLimiter"
    private const val MAX_RECORDS = 16
    private const val KB_PER_MB = 1024L

    data class Exit(
        val timestampMs: Long,
        val reason: Int,
        val description: String?,
        val importance: Int,
        val rssKb: Long,
    )

    fun isMemoryLimiterKill(reason: Int, description: String?): Boolean =
        reason == REASON_MEMORY_LIMITER ||
            (reason == REASON_OTHER && description?.contains(MEMORY_LIMITER_DESCRIPTION) == true)

    /** Memory-limiter exits newer than [lastSeenMs]; each exit is reported at most once. */
    fun newMemoryLimiterExits(records: List<Exit>, lastSeenMs: Long): List<Exit> =
        records.filter { it.timestampMs > lastSeenMs && isMemoryLimiterKill(it.reason, it.description) }

    /**
     * Returns the memory-limiter exits not seen before and moves the last-seen mark to the newest record of any kind, so an
     * ordinary exit is not examined again either.
     */
    fun process(prefs: SharedPreferences, records: List<Exit>): List<Exit> {
        val lastSeen = runCatching { prefs.getLong(KEY_LAST_SEEN_MS, 0L) }.getOrDefault(0L)
        val hits = newMemoryLimiterExits(records, lastSeen)
        val newest = records.maxOfOrNull { it.timestampMs } ?: lastSeen
        if (newest > lastSeen) prefs.edit { putLong(KEY_LAST_SEEN_MS, newest) }
        return hits
    }

    /** Fire and forget from Application.onCreate: the history query is an IPC call, so it runs off the main thread. */
    @JvmStatic
    fun reportAsync(application: Application) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        ApplicationScope.scope.launch {
            withContext(Dispatchers.IO) { runCatching { report(application) }.onFailure { Log.w(TAG, "exit history unavailable", it) } }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun report(context: Context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val records = manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_RECORDS).map {
            Exit(it.timestamp, it.reason, it.description, it.importance, it.rss)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        process(prefs, records).forEach {
            // println, not Log.w: release R8 strips v/d/i/w/e (proguard-rules.pro), and this line is the only record of the kill.
            Log.println(
                Log.WARN,
                TAG,
                "killed by the memory limiter at ${it.timestampMs}: importance=${it.importance} rss=${it.rssKb / KB_PER_MB}MB",
            )
        }
    }
}
