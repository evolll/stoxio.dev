package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import java.time.LocalDate

/**
 * Batch read boundary for return series derived exclusively from persisted market data.
 *
 * @author RollW
 */
interface TotalReturnSeriesProvider {
    fun loadStored(
        instrumentIds: List<InstrumentId>,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<TotalReturnSeries>
}
