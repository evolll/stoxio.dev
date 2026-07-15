package com.lamprism.stoxio.recommendation

/**
 * Transparent score adjustments applied without changing persisted base evidence.
 *
 * @author RollW
 */
data class RecommendationPersonalization(
    val baseRank: Int,
    val baseScore: Double,
    val riskAdjustment: Double,
    val diversificationAdjustment: Double,
    val marginalRiskAdjustment: Double,
    val existingPositionWeight: Double,
    val categoryExposure: Double,
    val candidateCorrelation: Double? = null,
    val annualizedVolatilityChange: Double? = null,
)
