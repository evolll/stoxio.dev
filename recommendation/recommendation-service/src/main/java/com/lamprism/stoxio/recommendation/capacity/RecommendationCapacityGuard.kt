package com.lamprism.stoxio.recommendation.capacity

/**
 * Single owner of recommendation storage protection state.
 *
 * @author RollW
 */
interface RecommendationCapacityGuard {
    fun snapshot(): RecommendationCapacitySnapshot
}
