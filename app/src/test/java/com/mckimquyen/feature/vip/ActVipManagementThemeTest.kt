package com.mckimquyen.feature.vip

import com.mckimquyen.ui.ActBase
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen must follow the app's own night-mode preference, which only ActBase applies. */
class ActVipManagementThemeTest {
    @Test
    fun `VIP screen inherits the app night-mode handling`() {
        assertTrue(ActBase::class.java.isAssignableFrom(ActVipManagement::class.java))
    }
}
