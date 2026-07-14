package com.lamprism.stoxio.recommendation.capacity

/**
 * Storage protection level applied to recommendation expansion and publication.
 *
 * @author RollW
 */
enum class RecommendationCapacityStatus {
    NORMAL,
    WARNING,
    PROTECTION,
    CRITICAL,
}
