package com.mckimquyen.feature.vip

internal enum class RewardedOutcome { GRANT_AND_SHOW, GRANT_SILENTLY, SHOW_FAILURE, IGNORE }

/** An earned reward is granted even when the screen was recreated during the ad; only the UI part needs a live screen. */
internal fun rewardedOutcome(earned: Boolean, screenAlive: Boolean): RewardedOutcome = when {
    earned && screenAlive -> RewardedOutcome.GRANT_AND_SHOW
    earned -> RewardedOutcome.GRANT_SILENTLY
    screenAlive -> RewardedOutcome.SHOW_FAILURE
    else -> RewardedOutcome.IGNORE
}
