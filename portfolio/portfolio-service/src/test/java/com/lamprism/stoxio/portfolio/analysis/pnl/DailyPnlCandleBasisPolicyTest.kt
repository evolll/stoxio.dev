package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import kotlin.test.Test
import kotlin.test.assertEquals

class DailyPnlCandleBasisPolicyTest {

    private val policy = DailyPnlCandleBasisPolicy()

    @Test
    fun `funds reuse collected forward adjusted candles before unit nav`() {
        val id = InstrumentId.of(InstrumentType.FUND, Region.CN, "019548")

        assertEquals(
            listOf(
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
                CandleAdjustmentBasis.UNIT_NAV,
            ),
            policy.candidatesFor(id),
        )
    }

    @Test
    fun `exchange traded instruments prefer raw candles before adjusted fallback`() {
        val id = InstrumentId.of(InstrumentType.STOCK, Region.CN, "600519")

        assertEquals(
            listOf(
                CandleAdjustmentBasis.RAW,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            ),
            policy.candidatesFor(id),
        )
    }
}
