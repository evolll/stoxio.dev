package com.lamprism.stoxio.recommendation.publication

/**
 * Outcome of an atomic recommendation publication attempt.
 *
 * @author RollW
 */
enum class RecommendationPublicationStatus {
    PUBLISHED,
    REPLAYED,
    CONFLICTING_PUBLICATION,
    STALE_GENERATION,
    CAPACITY_BLOCKED,
}
