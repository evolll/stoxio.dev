package com.lamprism.stoxio.recommendation.publication

/**
 * Atomic write boundary for current recommendation state and published evidence.
 *
 * @author RollW
 */
interface RecommendationPublisher {
    fun publish(request: RecommendationPublicationRequest): RecommendationPublicationResult
}
