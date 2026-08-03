package com.lamprism.stoxio.market.fund.collector.eastmoney

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.ObjectMapper

class EastMoneyFundParserTest {

    private val parser = EastMoneyFundParser(ObjectMapper())

    @Test
    fun `range parsing materializes only requested NAV points`() {
        val candles = parser.parseNavHistory(
            BODY.toByteArray(),
            LocalDate.of(2024, 1, 2),
            LocalDate.of(2024, 1, 2),
        )

        assertEquals(1, candles.size)
        assertEquals(LocalDate.of(2024, 1, 2), candles.single().date)
        assertEquals(1.1, candles.single().close.amount.toDouble(), 0.0001)
    }

    @Test
    fun `latest quote reads the final two NAV points without building history`() {
        val quote = parser.parseLatestQuote("000001", BODY.toByteArray())

        requireNotNull(quote)
        assertEquals(1.2, quote.last.amount.toDouble(), 0.0001)
        assertEquals(9.0909, quote.changePercent, 0.0001)
    }

    private companion object {
        private const val BODY =
            "var Data_netWorthTrend = " +
                    "[{\"x\":1704067200000,\"y\":1.0}," +
                    "{\"x\":1704153600000,\"y\":1.1}," +
                    "{\"x\":1704240000000,\"y\":1.2}];"
    }
}
