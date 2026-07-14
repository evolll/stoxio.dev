package com.lamprism.stoxio.recommendation

/**
 * Immutable model definition required to reproduce a published edition.
 *
 * @author RollW
 */
data class RecommendationModelSnapshot(
    val modelVersion: String = "",
    val analyticsVersion: String = "",
    val formulaVersion: String = "",
    val benchmarkConvention: String = "",
    val riskFreeRateConvention: String = "",
    val factors: List<RecommendationModelFactor> = emptyList(),
)
