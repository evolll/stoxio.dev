package com.lamprism.stoxio.recommendation.publication

/**
 * Result returned after applying recommendation publication consistency rules.
 *
 * @author RollW
 */
data class RecommendationPublicationResult(
    val status: RecommendationPublicationStatus,
    val generation: Long,
    val editionResourceId: String? = null,
)
