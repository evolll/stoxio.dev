package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.performance.InstrumentPerformanceResult
import com.lamprism.stoxio.market.performance.InstrumentPerformanceWindow
import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import java.time.LocalDate

/**
 * Web projection of one instrument performance window.
 *
 * @author RollW
 */
data class InstrumentPerformanceView(
    val instrumentId: String,
    val window: InstrumentPerformanceWindow,
    val dataDate: LocalDate,
    val adjustmentBasis: CandleAdjustmentBasis,
    val seriesStatus: TotalReturnSeriesStatus,
    val performance: PerformanceSnapshot,
) {
    companion object {
        @JvmStatic
        fun from(result: InstrumentPerformanceResult): InstrumentPerformanceView = InstrumentPerformanceView(
            instrumentId = result.instrumentId.canonical,
            window = result.window,
            dataDate = result.dataDate,
            adjustmentBasis = result.adjustmentBasis,
            seriesStatus = result.seriesStatus,
            performance = result.performance,
        )
    }
}
