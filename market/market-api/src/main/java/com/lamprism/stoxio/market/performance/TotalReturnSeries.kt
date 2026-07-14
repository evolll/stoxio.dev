package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis

/**
 * Dated return observations derived from one persisted candle series.
 *
 * @author RollW
 */
data class TotalReturnSeries(
    val instrumentId: InstrumentId,
    val adjustmentBasis: CandleAdjustmentBasis,
    val currency: String,
    val status: TotalReturnSeriesStatus,
    val observations: List<PerformanceObservation> = emptyList(),
)
