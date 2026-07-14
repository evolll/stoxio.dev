package com.lamprism.stoxio.recommendation

/**
 * Aggregate and dimensional data quality for a recommendation candidate.
 *
 * @author RollW
 */
data class RecommendationDataQuality(
    val eligibility: RecommendationEligibility = RecommendationEligibility.INELIGIBLE,
    val dimensions: List<RecommendationQualityDimension> = emptyList(),
)
