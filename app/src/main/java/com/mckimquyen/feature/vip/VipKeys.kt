package com.mckimquyen.feature.vip

import com.mckimquyen.BuildConfig

object VipKeys {
    private const val VIP_30D_DAYS = 30
    private const val VIP_3D_DAYS = 3

    private val CODE_TO_DAYS: Map<String, Int> by lazy {
        codeMap(BuildConfig.VIP_LEGACY_30D_CODE, BuildConfig.VIP_LEGACY_3D_CODE)
    }

    /** A build without the private codes has empty strings; an empty key must never be a redeemable code. */
    internal fun codeMap(code30d: String, code3d: String): Map<String, Int> =
        mapOf(code30d.trim().uppercase() to VIP_30D_DAYS, code3d.trim().uppercase() to VIP_3D_DAYS)
            .filterKeys { it.isNotEmpty() }

    /** Redeem codes handed to the SDK; the SDK is the only place that grants VIP from a code. */
    fun redeemCodes(): Map<String, Int> = CODE_TO_DAYS

    /** Days for a valid code, or null. Trims and uppercases before lookup. */
    fun lookupDays(rawInput: String): Int? = CODE_TO_DAYS[rawInput.trim().uppercase()]
}
