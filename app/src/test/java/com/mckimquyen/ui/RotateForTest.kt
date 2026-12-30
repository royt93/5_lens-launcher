package com.mckimquyen.ui

import android.content.res.Configuration
import android.content.res.Resources
import org.robolectric.RuntimeEnvironment
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * A rotation as a screen with `android:configChanges` gets it. `setQualifiers` alone leaves resources with an override
 * untouched, so the dispatch ActivityThread does on a device is repeated here.
 */
internal fun rotateForTest(qualifiers: String) {
    RuntimeEnvironment.setQualifiers(qualifiers)
    val manager = ReflectionHelpers.callStaticMethod<Any>(Class.forName("android.app.ResourcesManager"), "getInstance")
    // The method carries the "Locked" suffix up to API 30 only.
    val method = if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.R) "applyConfigurationToResourcesLocked"
    else "applyConfigurationToResources"
    ReflectionHelpers.callInstanceMethod<Any>(
        manager, method,
        ClassParameter.from(Configuration::class.java, Configuration(Resources.getSystem().configuration)),
        ClassParameter.from(Class.forName("android.content.res.CompatibilityInfo"), null)
    )
}
