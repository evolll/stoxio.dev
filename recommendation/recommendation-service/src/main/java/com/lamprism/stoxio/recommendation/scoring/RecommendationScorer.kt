package com.lamprism.stoxio.recommendation.scoring

import com.lamprism.stoxio.recommendation.AnalysisHorizon

/**
 * Deterministic versioned cross-sectional recommendation scoring boundary.
 *
 * @author RollW
 */
interface RecommendationScorer {
    fun score(
        horizon: AnalysisHorizon,
        candidates: List<RecommendationScoringCandidate>,
    ): RecommendationScoringResult
}
