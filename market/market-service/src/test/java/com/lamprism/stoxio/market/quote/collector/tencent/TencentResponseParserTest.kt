package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import kotlin.test.Test
import kotlin.test.assertEquals
import tools.jackson.databind.ObjectMapper

/**
 * Guards Tencent raw and forward-adjusted daily series selection.
 *
 * @author RollW
 */
class TencentResponseParserTest {

    private val parser = TencentResponseParser(ObjectMapper())

    @Test
    fun `selects the raw day series for raw candles`() {
        val candles = parser.parseDailyKline(
            body = BODY,
            symbol = "sh600519",
            adjustmentBasis = CandleAdjustmentBasis.RAW,
        )

        assertEquals(21.0, candles.single().close.amount.toDouble())
    }

    @Test
    fun `selects the qfq series for forward adjusted candles`() {
        val candles = parser.parseDailyKline(
            body = BODY,
            symbol = "sh600519",
            adjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
        )

        assertEquals(11.0, candles.single().close.amount.toDouble())
    }

    companion object {
        private const val BODY =
            """{"data":{"sh600519":{"qfqday":[["2026-07-17","10","11","12","9","100"]],"day":[["2026-07-17","20","21","22","19","200"]]}}}"""
    }
}
