package com.mckimquyen.feature.vip

import com.mckimquyen.BuildConfig

object VipKeys {
    private const val VIP_30D_DAYS = 30
    private const val VIP_3D_DAYS = 3

    private val CODE_TO_DAYS: Map<String, Int> by lazy {
        mapOf(
            BuildConfig.VIP_LEGACY_30D_CODE.uppercase() to VIP_30D_DAYS,
            BuildConfig.VIP_LEGACY_3D_CODE.uppercase() to VIP_3D_DAYS,
        )
    }

    /** Redeem codes handed to the SDK; the SDK is the only place that grants VIP from a code. */
    fun redeemCodes(): Map<String, Int> = CODE_TO_DAYS

    /** Days for a valid code, or null. Trims and uppercases before lookup. */
    fun lookupDays(rawInput: String): Int? = CODE_TO_DAYS[rawInput.trim().uppercase()]
}
