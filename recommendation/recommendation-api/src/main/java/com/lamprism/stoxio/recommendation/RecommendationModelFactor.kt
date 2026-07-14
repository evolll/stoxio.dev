package com.lamprism.stoxio.recommendation

/**
 * Versioned weight and direction for one recommendation model factor.
 *
 * @author RollW
 */
data class RecommendationModelFactor(
    val name: String = "",
    val horizon: AnalysisHorizon = AnalysisHorizon.MEDIUM,
    val weight: Double = 0.0,
    val higherIsBetter: Boolean = true,
)
