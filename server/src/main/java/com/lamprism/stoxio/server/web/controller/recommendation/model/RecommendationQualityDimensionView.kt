package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.recommendation.RecommendationQualityDimension
import com.lamprism.stoxio.recommendation.RecommendationQualityDimensionName
import com.lamprism.stoxio.recommendation.RecommendationQualityStatus
import java.time.Instant

/**
 * Web projection of one recommendation quality dimension without upstream provenance.
 *
 * @author RollW
 */
data class RecommendationQualityDimensionView(
    val name: RecommendationQualityDimensionName,
    val status: RecommendationQualityStatus,
    val dataAsOf: Instant?,
    val actualObservations: Int?,
    val requiredObservations: Int?,
    val reason: String?,
) {
    companion object {
        @JvmStatic
        fun from(dimension: RecommendationQualityDimension): RecommendationQualityDimensionView =
            RecommendationQualityDimensionView(
                name = dimension.name,
                status = dimension.status,
                dataAsOf = dimension.dataAsOf,
                actualObservations = dimension.actualObservations,
                requiredObservations = dimension.requiredObservations,
                reason = dimension.reason,
            )
    }
}
