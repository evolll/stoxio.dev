package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import org.springframework.stereotype.Component

/**
 * Resolves the persisted candle series that daily P/L may use for an instrument.
 *
 * The fund collector exposes NAV data through both forward-adjusted and unit-NAV series. The
 * scheduled collector currently materializes the former, so it remains the first choice to avoid
 * fetching and storing a duplicate series.
 */
@Component
class DailyPnlCandleBasisPolicy {

    fun candidatesFor(id: InstrumentId): List<CandleAdjustmentBasis> {
        return if (id.type == InstrumentType.FUND) {
            FUND_BASES
        } else {
            DEFAULT_BASES
        }
    }

    private companion object {
        private val DEFAULT_BASES = listOf(
            CandleAdjustmentBasis.RAW,
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
        )
        private val FUND_BASES = listOf(
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
            CandleAdjustmentBasis.UNIT_NAV,
        )
    }
}
