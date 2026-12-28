package com.mckimquyen.services

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import com.mckimquyen.app.ApplicationScope
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.util.Logger
import com.mckimquyen.util.UtilApp
import com.mckimquyen.util.UtilIconPackManager
import com.mckimquyen.util.UtilSettings
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Immutable result produced by one PackageManager scan. */
data class AppRefreshSnapshot(
    val apps: List<App>,
    val icons: Map<String, Bitmap> = emptyMap(),
    val shells: List<App>? = null
) {
    companion object {
        /**
         * Splits loaded apps into a bitmap-free app list plus the bitmaps for [BitmapCache].
         * CORE-003: an app whose icon failed to load (NameNotFoundException, missing resource,
         * OOM) is still kept - it has no cached bitmap, so the UI's existing cache-miss path
         * reloads or shows a placeholder, and the app stays launchable instead of vanishing.
         */
        fun fromLoaded(loadedApps: List<App>): AppRefreshSnapshot {
            val apps = ArrayList<App>(loadedApps.size)
            val icons = LinkedHashMap<String, Bitmap>(loadedApps.size)
            loadedApps.forEach { app ->
                apps.add(app.copy(icon = null))
                val icon = app.icon
                if (icon != null) {
                    icons[app.iconCacheKey] = icon
                } else {
                    Logger.w("TaskUpdateApps: no icon for ${app.packageName}; kept without bitmap")
                }
            }
            return AppRefreshSnapshot(apps.toList(), icons.toMap())
        }
    }
}

/** Application-owned refresh state; Activities can re-observe it after recreation. */
sealed interface AppRefreshState {
    data object Idle : AppRefreshState
    data class Loading(val generation: Long) : AppRefreshState
    data class Ready(val generation: Long, val apps: List<App>) : AppRefreshState
    data class Error(val generation: Long, val cause: Throwable) : AppRefreshState
}

/**
 * Serializes installed-app refreshes. A new request cancels the previous scan and a
 * generation guard prevents a stale loader from committing even if cancellation is late.
 * This object must be created once by [Application], not once per package event.
 */
class TaskUpdateApps @JvmOverloads constructor(
    private val packageManager: PackageManager,
    context: Context,
    private val application: Application,
    private val scope: CoroutineScope = ApplicationScope.scope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val debounceMillis: Long = PACKAGE_EVENT_DEBOUNCE_MS,
    private val loader: (suspend () -> AppRefreshSnapshot)? = null
) {
    private val appContext = context.applicationContext ?: application.applicationContext ?: context
    private val requestedGeneration = AtomicLong(0L)
    private val jobLock = Any()

    @Volatile
    private var refreshJob: Job? = null

    // FISH-008 Phase 2: cached result of the last PackageManager scan, so switchLens() can
    // re-run only the cheap per-lens DB merge instead of re-scanning PackageManager.
    @Volatile
    private var lastShells: List<App>? = null

    private val _state = MutableStateFlow<AppRefreshState>(AppRefreshState.Idle)
    val state: StateFlow<AppRefreshState> = _state.asStateFlow()

    /** Non-blocking Java-compatible entry point. Full PackageManager rescan. */
    fun execute(): Job {
        // Rescan có thể đổi icon pack/key; bỏ shells cũ ngay để switchLens chen vào giữa
        // debounce/scan không merge và commit lại icon của pack trước đó.
        lastShells = null
        return launchGuarded {
            if (debounceMillis > 0) delay(debounceMillis)
            loader?.invoke() ?: loadSnapshot()
        }
    }

    /**
     * FISH-008 Phase 2: cheap lens switch - re-runs only the per-lens DB merge over the
     * PackageManager scan cached by the last [execute] ([lastShells]), instead of re-scanning
     * PackageManager. Falls back to a full [execute] if nothing is cached yet (e.g. called
     * before the first load finished). Goes through the same generation guard as [execute], so
     * a lens switch racing a background app-list refresh resolves "latest generation wins"
     * exactly like today.
     */
    fun switchLens(lensId: String): Job {
        if (lastShells == null) return execute()
        return launchGuarded { mergeCachedShells(lensId) ?: loadSnapshot() }
    }

    /** Awaitable compatibility entry point used by tests and coroutine callers. */
    suspend fun executeAsync() {
        execute().join()
    }

    fun cancel() {
        synchronized(jobLock) {
            requestedGeneration.incrementAndGet()
            refreshJob?.cancel()
            refreshJob = null
        }
    }

    private fun launchGuarded(block: suspend () -> AppRefreshSnapshot): Job {
        return synchronized(jobLock) {
            // Taken under the lock: two racing callers must launch in the order they got their numbers, or the older job cancels the newer and never commits.
            val generation = requestedGeneration.incrementAndGet()
            refreshJob?.cancel()
            scope.launch {
                _state.value = AppRefreshState.Loading(generation)
                try {
                    var attempt = 0
                    var baseVersion = RAppsSingleton.instance.snapshotVersion
                    var snapshot = withContext(ioDispatcher) {
                        AppPersistent.awaitPendingWrites()
                        block()
                    }
                    ensureActive()
                    // A pin, hide or lock changes the singleton before its Room write lands, so a result read earlier would undo it.
                    // Re-reading Room over the scanned shells is cheap; a full PackageManager scan is only repeated when there are none.
                    while (++attempt < MAX_STALE_RETRIES && RAppsSingleton.instance.snapshotVersion != baseVersion) {
                        baseVersion = RAppsSingleton.instance.snapshotVersion
                        val previous = snapshot
                        snapshot = withContext(ioDispatcher) {
                            AppPersistent.awaitPendingWrites()
                            previous.shells?.let { remergeShells(it) } ?: block()
                        }
                        ensureActive()
                    }
                    withContext(mainDispatcher) {
                        if (requestedGeneration.get() == generation) {
                            commit(generation, snapshot)
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Logger.e("TaskUpdateApps: refresh failed for generation $generation", error)
                    withContext(mainDispatcher) {
                        if (requestedGeneration.get() == generation) {
                            _state.value = AppRefreshState.Error(generation, error)
                        }
                    }
                }
            }.also { refreshJob = it }
        }
    }

    private suspend fun loadSnapshot(): AppRefreshSnapshot {
        Logger.d("TaskUpdateApps: loading installed apps")
        val utilSettings = UtilSettings(appContext)
        val iconPacks = UtilIconPackManager().getAvailableIconPacksWithIcons(true, application)
        val selectedIconPackPackageName = utilSettings.iconPackPackageName(iconPacks)
        val shells = UtilApp.getAppShells(
            packageManager,
            appContext,
            application,
            selectedIconPackPackageName
        )
        val lensId = utilSettings.getString(UtilSettings.KEY_ACTIVE_LENS_ID) ?: LensWorkspace.DEFAULT_LENS_ID
        val loadedApps = UtilApp.mergeLensPersistence(shells, lensId, utilSettings.sortType)
        return stripIcons(loadedApps).copy(shells = shells)
    }

    /** Re-runs only the cheap per-lens merge over [lastShells]; null if nothing is cached yet. */
    private suspend fun mergeCachedShells(lensId: String): AppRefreshSnapshot? {
        val shells = lastShells ?: return null
        val utilSettings = UtilSettings(appContext)
        val loadedApps = UtilApp.mergeLensPersistence(shells, lensId, utilSettings.sortType)
        return stripIcons(loadedApps)
    }

    private suspend fun remergeShells(shells: List<App>): AppRefreshSnapshot {
        val utilSettings = UtilSettings(appContext)
        val lensId = utilSettings.getString(UtilSettings.KEY_ACTIVE_LENS_ID) ?: LensWorkspace.DEFAULT_LENS_ID
        return stripIcons(UtilApp.mergeLensPersistence(shells, lensId, utilSettings.sortType)).copy(shells = shells)
    }

    private fun stripIcons(loadedApps: List<App>): AppRefreshSnapshot = AppRefreshSnapshot.fromLoaded(loadedApps)

    private fun commit(generation: Long, snapshot: AppRefreshSnapshot) {
        // Chỉ generation được chấp nhận mới được publish cache dùng cho lần đổi lens sau.
        snapshot.shells?.let { lastShells = it }
        RAppsSingleton.instance.replaceSnapshot(snapshot.apps, snapshot.icons)
        _state.value = AppRefreshState.Ready(generation, snapshot.apps.toList())
        Logger.d("TaskUpdateApps: committed generation $generation (${snapshot.apps.size} apps)")

        val intent = Intent(application, BroadcastReceivers.AppsLoadedReceiver::class.java)
        application.sendBroadcast(intent)
    }

    companion object {
        const val PACKAGE_EVENT_DEBOUNCE_MS = 150L
        const val MAX_STALE_RETRIES = 3
    }
}
