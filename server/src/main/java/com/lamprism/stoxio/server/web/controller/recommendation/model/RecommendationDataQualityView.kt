package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.recommendation.RecommendationDataQuality
import com.lamprism.stoxio.recommendation.RecommendationEligibility

/**
 * Web projection of recommendation data quality without upstream provenance.
 *
 * @author RollW
 */
data class RecommendationDataQualityView(
    val eligibility: RecommendationEligibility,
    val dimensions: List<RecommendationQualityDimensionView>,
) {
    companion object {
        @JvmStatic
        fun from(quality: RecommendationDataQuality): RecommendationDataQualityView =
            RecommendationDataQualityView(
                eligibility = quality.eligibility,
                dimensions = quality.dimensions.map(RecommendationQualityDimensionView::from),
            )
    }
}
