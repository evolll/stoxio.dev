package com.lamprism.stoxio.recommendation

/**
 * Aggregate eligibility derived from recommendation data quality.
 *
 * @author RollW
 */
enum class RecommendationEligibility {
    COMPLETE,
    DEGRADED,
    INELIGIBLE,
}
