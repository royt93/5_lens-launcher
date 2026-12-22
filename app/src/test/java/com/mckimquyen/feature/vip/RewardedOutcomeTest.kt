package com.mckimquyen.feature.vip

import org.junit.Assert.assertEquals
import org.junit.Test

class RewardedOutcomeTest {
    @Test
    fun `an earned reward on a live screen is granted and shown`() {
        assertEquals(RewardedOutcome.GRANT_AND_SHOW, rewardedOutcome(earned = true, screenAlive = true))
    }

    @Test
    fun `an earned reward is still granted when the screen was recreated during the ad`() {
        assertEquals(RewardedOutcome.GRANT_SILENTLY, rewardedOutcome(earned = true, screenAlive = false))
    }

    @Test
    fun `a dismissed ad on a live screen shows the failure dialog`() {
        assertEquals(RewardedOutcome.SHOW_FAILURE, rewardedOutcome(earned = false, screenAlive = true))
    }

    @Test
    fun `a dismissed ad on a gone screen does nothing`() {
        assertEquals(RewardedOutcome.IGNORE, rewardedOutcome(earned = false, screenAlive = false))
    }
}
