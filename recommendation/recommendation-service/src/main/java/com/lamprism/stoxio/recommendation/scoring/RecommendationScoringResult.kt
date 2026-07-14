package com.lamprism.stoxio.recommendation.scoring

import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationModelSnapshot

/**
 * Complete reproducible output of one horizon's cross-sectional score.
 *
 * @author RollW
 */
data class RecommendationScoringResult(
    val model: RecommendationModelSnapshot,
    val candidates: List<RecommendationCandidateSnapshot>,
)
