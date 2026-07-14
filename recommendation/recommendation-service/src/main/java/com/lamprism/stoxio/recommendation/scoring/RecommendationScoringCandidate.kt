package com.lamprism.stoxio.recommendation.scoring

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import com.lamprism.stoxio.recommendation.RecommendationRecallReason

/**
 * Persisted market evidence ready for cross-sectional recommendation scoring.
 *
 * @author RollW
 */
data class RecommendationScoringCandidate(
    val instrumentId: InstrumentId,
    val instrumentName: String,
    val category: String?,
    val performance: PerformanceSnapshot,
    val recallReasons: List<RecommendationRecallReason>,
    val adjustmentBasis: CandleAdjustmentBasis,
    val seriesStatus: TotalReturnSeriesStatus,
    val benchmarkInstrumentId: InstrumentId,
    val benchmarkSeriesStatus: TotalReturnSeriesStatus,
)
