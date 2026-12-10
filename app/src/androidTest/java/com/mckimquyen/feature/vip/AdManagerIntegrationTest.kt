package com.mckimquyen.feature.vip

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mckimquyen.testing.VipTestConfig
import com.roy.sdkadbmob.AdManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdManagerIntegrationTest {
    @get:org.junit.Rule val deviceStateGuard = com.mckimquyen.testing.DeviceStateGuard()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        VipTestConfig.install()
        AdManager.clearVipByKey()
        VipPrefs(context).clearGrantedAtMs()
        VipPrefs(context).clearVipDays()
    }

    @org.junit.After
    fun tearDown() {
        AdManager.clearVipByKey()
        VipTestConfig.resetRedeemLedger()
        VipTestConfig.resetActivationBackoff()
    }

    @Test
    fun cleanStateIsNotVip() {
        assertFalse(AdManager.isVIPMember())
        assertFalse(AdManager.isVipByKeyActive())
    }

    @Test
    fun redeemCodeActivatesVipAndRevokeClearsIt() {
        assertTrue(AdManager.activateVipByKey(context, VipTestConfig.threeDayCode, 0))
        assertTrue(AdManager.isVipByKeyActive())
        AdManager.clearVipByKey()
        assertFalse(AdManager.isVipByKeyActive())
    }

    @Test
    fun redeemDoesNotChangeTheConfiguredSecret() {
        val before = AdManager.adConfig.vipKeySecret
        AdManager.activateVipByKey(context, VipTestConfig.threeDayCode, 0)
        assertEquals("redeem must never swap the integrity secret", before, AdManager.adConfig.vipKeySecret)
    }

    @Test
    fun wrongCodeIsRejectedAndLeavesUserFree() {
        assertFalse(AdManager.activateVipByKey(context, "${VipTestConfig.threeDayCode}_WRONG", 0))
        assertFalse(AdManager.isVipByKeyActive())
    }

    @Test
    fun lowercaseCodeIsAcceptedAfterCallSiteNormalisation() {
        val normalised = VipTestConfig.threeDayCode.lowercase().trim().uppercase()
        assertTrue(AdManager.activateVipByKey(context, normalised, 0))
        assertTrue(AdManager.isVipByKeyActive())
    }

    @Test
    fun rewardedGrantUsesTrustedApiNotTheSecret() {
        val secretBefore = AdManager.adConfig.vipKeySecret
        assertTrue(AdManager.grantVipDays(context, 3))
        assertTrue(AdManager.isVipByKeyActive())
        assertEquals(secretBefore, AdManager.adConfig.vipKeySecret)
    }

    @Test
    fun thirtyDayCodeGrantsLongerExpiryThanThreeDayCode() {
        assertTrue(AdManager.activateVipByKey(context, VipTestConfig.threeDayCode, 0))
        val short = AdManager.getVipByKeyExpiry()
        AdManager.clearVipByKey()
        assertTrue(AdManager.activateVipByKey(context, VipTestConfig.thirtyDayCode, 0))
        assertTrue("30d expiry must exceed 3d expiry", AdManager.getVipByKeyExpiry() > short)
    }
}
