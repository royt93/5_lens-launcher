package com.mckimquyen.adt

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import com.mckimquyen.app.ApplicationScope
import com.mckimquyen.app.RAppsSingleton
import com.mckimquyen.model.App
import com.mckimquyen.util.UtilApp
import java.util.function.Consumer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Reloads an icon that BitmapCache dropped (memory trim, LRU), so a list row is not stuck on the launcher mark. */
internal class AppIconReloader(
    private val scope: CoroutineScope = ApplicationScope.scope,
    private val load: suspend (Application, App) -> Bitmap? = { application, app ->
        UtilApp.loadSingleAppIcon(application, app.packageName.toString(), app.iconResId, app.name.toString(), app.userId)
    },
    private val store: (String, Bitmap) -> Unit = { key, bitmap -> RAppsSingleton.instance.setAppIcon(key, bitmap) }
) {
    // Touched only on the scope's dispatcher (Main), so no lock.
    private val inFlight = HashSet<String>()

    fun request(application: Application, app: App, onLoaded: Consumer<Bitmap>) {
        val key = app.iconCacheKey
        if (key.isBlank() || !inFlight.add(key)) return
        scope.launch {
            try {
                val icon = load(application, app) ?: return@launch
                store(key, icon)
                onLoaded.accept(icon)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Icon reload failed for $key", e)
            } finally {
                inFlight.remove(key)
            }
        }
    }

    private companion object {
        const val TAG = "AppIconReloader"
    }
}
