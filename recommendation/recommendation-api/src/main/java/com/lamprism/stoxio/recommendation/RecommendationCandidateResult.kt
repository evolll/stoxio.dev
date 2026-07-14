package com.lamprism.stoxio.recommendation

/**
 * Explicit result of resolving a recommendation candidate reference.
 *
 * @author RollW
 */
data class RecommendationCandidateResult(
    val status: RecommendationCandidateResultStatus,
    val candidate: RecommendationCandidateSnapshot? = null,
)
