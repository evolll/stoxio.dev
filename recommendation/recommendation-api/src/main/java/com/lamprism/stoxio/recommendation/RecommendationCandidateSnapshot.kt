package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.performance.PerformanceSnapshot

/**
 * Complete deterministic evidence for one ranked candidate and horizon.
 *
 * @author RollW
 */
data class RecommendationCandidateSnapshot(
    val instrumentId: String = "",
    val instrumentName: String = "",
    val category: String? = null,
    val horizon: AnalysisHorizon = AnalysisHorizon.MEDIUM,
    val rank: Int = 0,
    val score: Double = 0.0,
    val recallReasons: List<RecommendationRecallReason> = emptyList(),
    val performance: PerformanceSnapshot = PerformanceSnapshot(),
    val factors: List<RecommendationFactorSnapshot> = emptyList(),
    val quality: RecommendationDataQuality = RecommendationDataQuality(),
)
