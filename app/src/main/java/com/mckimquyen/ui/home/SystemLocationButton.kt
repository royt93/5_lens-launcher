package com.mckimquyen.ui.home

import android.annotation.SuppressLint
import android.app.Activity
import android.app.permissionui.LocationButtonClient
import android.app.permissionui.LocationButtonProviderFactory
import android.app.permissionui.LocationButtonRequest
import android.app.permissionui.LocationButtonSession
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import com.mckimquyen.util.Logger

/**
 * Android 17's location button: the system draws it into this surface and its tap grants precise location for the session only.
 * Play requires it for one-off uses, and the manifest asks for FINE_LOCATION through it alone.
 *
 * [onResult] gets the user's answer, or null when the system could not show the button. The session closes when the view leaves.
 * ponytail: the platform API directly, because androidx.core.locationbutton (1.0.0-alpha01) needs AGP 9.1; switch after that upgrade.
 */
@RequiresApi(37)
@SuppressLint("ViewConstructor")
internal class SystemLocationButton(
    private val activity: Activity,
    private val onResult: (Boolean?) -> Unit
) : SurfaceView(activity) {

    private var session: LocationButtonSession? = null
    private var requested = false

    /** Width and height last handed to the system, which draws the button at exactly that size. */
    private var sentSize: Pair<Int, Int>? = null

    @get:androidx.annotation.VisibleForTesting
    val isShowingSystemButton: Boolean get() = session != null

    @get:androidx.annotation.VisibleForTesting
    val systemButtonSize: Pair<Int, Int>? get() = if (session != null) sentSize else null

    init {
        // Without it the dialog window sits above the surface and takes the tap.
        setZOrderOnTop(true)
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            openSessionOnce()
            matchSize()
        }
        addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                session?.close()
                session = null
                sentSize = null
                requested = false
            }
        })
    }

    // Rotation and split screen do not recreate the host screen, so the open session has to be told.
    private fun matchSize() {
        val open = session ?: return
        if (width == 0 || height == 0 || sentSize == width to height) return
        sentSize = width to height
        open.changeConfiguration(resources.configuration)
        open.resize(width, height)
    }

    private fun openSessionOnce() {
        if (requested || width == 0 || height == 0 || !isAttachedToWindow) return
        val token = hostToken ?: return
        val shownOn = display ?: return
        requested = true
        sentSize = width to height
        val request = LocationButtonRequest.Builder(width, height, resources.configuration)
            .setTextType(LocationButtonSession.TEXT_TYPE_USE_PRECISE_LOCATION)
            .build()
        try {
            LocationButtonProviderFactory.create(activity).openSession(
                activity, token, shownOn.displayId, request, activity.mainExecutor, object : LocationButtonClient {
                    override fun onSessionOpened(opened: LocationButtonSession) {
                        if (!isAttachedToWindow) {
                            opened.close()
                            return
                        }
                        session = opened
                        setChildSurfacePackage(opened.surfacePackage)
                        matchSize()
                    }

                    override fun onPermissionResult(granted: Boolean) = onResult(granted)

                    override fun onSessionError(error: Throwable) {
                        Logger.e("SystemLocationButton: session failed", error)
                        onResult(null)
                    }
                }
            )
        } catch (error: RuntimeException) {
            Logger.e("SystemLocationButton: cannot open a session", error)
            onResult(null)
        }
    }
}
