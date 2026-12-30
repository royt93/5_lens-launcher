package com.mckimquyen.services

import android.content.pm.LauncherApps
import android.os.UserHandle

/**
 * ACTION_PACKAGE_* broadcasts only reach the user an app was installed for, so installs, updates and removals inside a
 * work profile arrive here instead. The own user is skipped: [BroadcastReceivers.AppsUpdatedReceiver] covers it.
 */
class ProfilePackageCallback @JvmOverloads constructor(
    private val ownUser: UserHandle,
    private val onProfileAppsChanged: () -> Unit = { AppEventManager.notifyAppsUpdated() }
) : LauncherApps.Callback() {

    override fun onPackageAdded(packageName: String?, user: UserHandle?) = changed(user)

    override fun onPackageRemoved(packageName: String?, user: UserHandle?) = changed(user)

    override fun onPackageChanged(packageName: String?, user: UserHandle?) = changed(user)

    override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = changed(user)

    override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = changed(user)

    private fun changed(user: UserHandle?) {
        if (user != null && user != ownUser) onProfileAppsChanged()
    }
}
