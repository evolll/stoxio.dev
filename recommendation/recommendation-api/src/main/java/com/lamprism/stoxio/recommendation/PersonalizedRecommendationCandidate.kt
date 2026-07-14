package com.lamprism.stoxio.recommendation

/**
 * Ephemeral user-specific rank wrapped around immutable base candidate evidence.
 *
 * @author RollW
 */
data class PersonalizedRecommendationCandidate(
    val candidate: RecommendationCandidateSnapshot,
    val rank: Int,
    val score: Double,
    val personalization: RecommendationPersonalization,
)
