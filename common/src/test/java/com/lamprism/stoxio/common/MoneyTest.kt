package com.lamprism.stoxio.common

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyTest {

    @Test
    fun `compact string preserves normal monetary scale`() {
        val money = Money.of(BigDecimal("1800.00"), "cny")

        assertEquals("CNY1800.00", money.toCompactString())
    }

    @Test
    fun `compact string rounds excessive scale`() {
        val money = Money.of(BigDecimal("1.12345678901234567890"), "CNY")

        assertEquals("CNY1.123457", money.toCompactString())
        assertEquals(BigDecimal("1.12345678901234567890"), money.amount)
    }

    @Test
    fun `compact string limits scale after rounding carries`() {
        val money = Money.of(BigDecimal("999.9999999"), "CNY")

        assertEquals("CNY1000.000000", money.toCompactString())
    }
}
