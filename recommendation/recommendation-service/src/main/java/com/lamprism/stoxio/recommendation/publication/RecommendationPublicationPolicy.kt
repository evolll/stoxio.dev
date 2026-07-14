package com.lamprism.stoxio.recommendation.publication

/**
 * Pure decision policy for idempotent and monotonically ordered publication.
 *
 * @author RollW
 */
class RecommendationPublicationPolicy {

    fun decide(
        existingContentHash: String?,
        currentGeneration: Long?,
        incomingGeneration: Long,
        incomingContentHash: String,
    ): RecommendationPublicationStatus {
        if (existingContentHash != null) {
            return if (existingContentHash == incomingContentHash) {
                RecommendationPublicationStatus.REPLAYED
            } else {
                RecommendationPublicationStatus.CONFLICTING_PUBLICATION
            }
        }
        if (currentGeneration != null && incomingGeneration <= currentGeneration) {
            return RecommendationPublicationStatus.STALE_GENERATION
        }
        return RecommendationPublicationStatus.PUBLISHED
    }
}
