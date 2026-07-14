package com.lamprism.stoxio.recommendation

import java.time.Instant

/**
 * Evidence for one recommendation data-quality dimension.
 *
 * @author RollW
 */
data class RecommendationQualityDimension(
    val name: RecommendationQualityDimensionName = RecommendationQualityDimensionName.PRICE_HISTORY,
    val status: RecommendationQualityStatus = RecommendationQualityStatus.UNAVAILABLE,
    val source: String? = null,
    val dataAsOf: Instant? = null,
    val actualObservations: Int? = null,
    val requiredObservations: Int? = null,
    val reason: String? = null,
)
