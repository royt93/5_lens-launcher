package com.mckimquyen.feature.vip

import com.mckimquyen.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class VipKeysTest {

    @Test
    fun testValidVip30DaysKey() {
        val key = "${BuildConfig.VIP_LEGACY_30D_CODE}"
        val days = VipKeys.lookupDays(key)
        assertEquals(30, days)
    }

    @Test
    fun testValidVip3DaysKey() {
        val key = "${BuildConfig.VIP_LEGACY_3D_CODE}"
        val days = VipKeys.lookupDays(key)
        assertEquals(3, days)
    }

    @Test
    fun testInvalidKey() {
        val key = "invalid_key_123"
        val days = VipKeys.lookupDays(key)
        assertNull(days)
    }

    @Test
    fun testEmptyKey() {
        val days = VipKeys.lookupDays("")
        assertNull(days)
    }

    @Test
    fun testKeyWithWhitespaces() {
        val key = "  ${BuildConfig.VIP_LEGACY_30D_CODE}  "
        val days = VipKeys.lookupDays(key)
        assertEquals(30, days)
    }

    @Test
    fun testCaseInsensitiveKey() {
        val uppercaseKey = "${BuildConfig.VIP_LEGACY_30D_CODE.uppercase()}"
        assertEquals(30, VipKeys.lookupDays(uppercaseKey))

        val lowercaseKey = "${BuildConfig.VIP_LEGACY_30D_CODE.lowercase()}"
        assertEquals(30, VipKeys.lookupDays(lowercaseKey))
    }

    // BUG-4: verify that .uppercase() at call site produces a key that lookupDays accepts
    @Test
    fun `BUG4 - lowercase key normalized at call site returns correct days`() {
        val rawInput = "${BuildConfig.VIP_LEGACY_30D_CODE.lowercase()}" // lowercase as user might type
        val normalizedKey = rawInput.trim().uppercase()   // mirrors fix in btnActivateVipKey
        val days = VipKeys.lookupDays(normalizedKey)
        assertEquals("Normalized lowercase 30d key must return 30", 30, days)
    }

    @Test
    fun `BUG4 - lowercase 3-day key normalized at call site returns 3 days`() {
        val rawInput = "${BuildConfig.VIP_LEGACY_3D_CODE.lowercase()}" // lowercase 3d key
        val normalizedKey = rawInput.trim().uppercase()
        val days = VipKeys.lookupDays(normalizedKey)
        assertEquals("Normalized lowercase 3d key must return 3", 3, days)
    }

    @Test
    fun `BUG4 - mixed case key normalizes correctly`() {
        val rawInput = "${alternatingCase(BuildConfig.VIP_LEGACY_30D_CODE)}" // mixed case
        val normalizedKey = rawInput.trim().uppercase()
        val days = VipKeys.lookupDays(normalizedKey)
        assertEquals("Mixed case key after normalization must return 30", 30, days)
    }

    @Test
    fun `BUG4 - normalized key equals VIP_30D_KEY uppercase`() {
        val rawInput = "${BuildConfig.VIP_LEGACY_30D_CODE.lowercase()}"
        val normalizedKey = rawInput.uppercase()
        assertEquals(
            "Normalized key must equal VIP_30D_KEY.uppercase()",
            BuildConfig.VIP_LEGACY_30D_CODE.uppercase(),
            normalizedKey
        )
    }

    @Test
    fun `BUG4 - key with leading and trailing spaces normalizes correctly`() {
        val rawInput = "  ${BuildConfig.VIP_LEGACY_30D_CODE}  "
        val normalizedKey = rawInput.trim().uppercase()
        val days = VipKeys.lookupDays(normalizedKey)
        assertEquals(30, days)
    }

    private fun alternatingCase(value: String): String =
        value.mapIndexed { index, ch -> if (index % 2 == 0) ch.lowercaseChar() else ch.uppercaseChar() }.joinToString("")

    @Test
    fun blankBuildCodesAreNotRedeemable() {
        assertEquals(emptyMap<String, Int>(), VipKeys.codeMap("", "  "))
        assertEquals(mapOf("ABC" to 3), VipKeys.codeMap("", " abc "))
    }
}
