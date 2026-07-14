package com.lamprism.stoxio.recommendation.capacity

/**
 * Current database footprint and the resulting recommendation protection level.
 *
 * @author RollW
 */
data class RecommendationCapacitySnapshot(
    val databaseBytes: Long,
    val status: RecommendationCapacityStatus,
)
