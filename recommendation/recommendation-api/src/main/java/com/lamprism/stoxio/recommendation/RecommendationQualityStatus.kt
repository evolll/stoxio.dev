package com.lamprism.stoxio.recommendation

/**
 * Data-quality state for recommendation evidence.
 *
 * @author RollW
 */
enum class RecommendationQualityStatus {
    AVAILABLE,
    PARTIAL,
    STALE,
    UNAVAILABLE,
    CONFLICTING,
    NOT_APPLICABLE,
}
