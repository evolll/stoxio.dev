package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import java.time.LocalDate

/**
 * Exact performance result derived from one persisted instrument return series.
 *
 * @author RollW
 */
data class InstrumentPerformanceResult(
    val instrumentId: InstrumentId,
    val window: InstrumentPerformanceWindow,
    val dataDate: LocalDate,
    val adjustmentBasis: CandleAdjustmentBasis,
    val seriesStatus: TotalReturnSeriesStatus,
    val performance: PerformanceSnapshot,
)
