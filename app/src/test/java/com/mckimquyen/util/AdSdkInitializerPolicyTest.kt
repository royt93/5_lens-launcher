package com.mckimquyen.util

import com.mckimquyen.ui.ActHome
import com.mckimquyen.ui.ActSettings
import com.mckimquyen.ui.SplashAct
import org.junit.Assert.assertTrue
import org.junit.Test

class AdSdkInitializerPolicyTest {
    @Test
    fun appOpenNeverShowsOnHomeOrSettingsWhenReturningToTheApp() {
        val excluded = AdSdkInitializer.appOpenExcludedActivities()
        assertTrue("the launcher home must never be covered by an ad", ActHome::class.java in excluded)
        assertTrue("resuming Settings must not trigger an automatic App Open", ActSettings::class.java in excluded)
        assertTrue(SplashAct::class.java in excluded)
    }
}
