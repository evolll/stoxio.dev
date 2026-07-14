package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.recommendation.RecommendationPersonalization

/**
 * Web projection of transparent user-specific score adjustments.
 *
 * @author RollW
 */
data class RecommendationPersonalizationView(
    val baseRank: Int,
    val baseScore: Double,
    val riskAdjustment: Double,
    val diversificationAdjustment: Double,
    val existingPositionWeight: Double,
    val categoryExposure: Double,
) {
    companion object {
        @JvmStatic
        fun from(value: RecommendationPersonalization): RecommendationPersonalizationView =
            RecommendationPersonalizationView(
                baseRank = value.baseRank,
                baseScore = value.baseScore,
                riskAdjustment = value.riskAdjustment,
                diversificationAdjustment = value.diversificationAdjustment,
                existingPositionWeight = value.existingPositionWeight,
                categoryExposure = value.categoryExposure,
            )
    }
}
