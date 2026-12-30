package com.mckimquyen.search

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class QuickActionSmallNumbersTest {

    private fun calculate(text: String) = QuickActionEngine.resolveCalculator(text)?.value
    private fun convert(text: String) = QuickActionEngine.resolveUnitConversion(text)?.value

    @Test
    fun `a tiny result is not shown as zero`() {
        assertEquals("0.00001", calculate("1/100000"))
        assertEquals("-0.00001", calculate("-1/100000"))
        assertEquals("0.00006", calculate("6/100000"))
        assertEquals("0.000006214 mi", convert("1 cm to mi"))
    }

    @Test
    fun `ordinary results keep their format`() {
        assertEquals("0.3333", calculate("1/3"))
        assertEquals("0", calculate("5-5"))
    }

    @Test
    fun `degree signs are accepted`() {
        assertEquals("212 °F", convert("100 °C to °F"))
        assertEquals("212 f", convert("100 c to f"))
    }
}
