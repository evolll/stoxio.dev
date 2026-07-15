package com.lamprism.stoxio.recommendation.scoring

import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationModelFactor
import com.lamprism.stoxio.recommendation.RecommendationModelSnapshot

/**
 * Immutable first-generation recommendation model manifest.
 *
 * @author RollW
 */
object RecommendationModelPolicy {
    const val MODEL_VERSION = "multifactor-v2"

    const val TOTAL_RETURN = "totalReturn"
    const val SHARPE_RATIO = "sharpeRatio"
    const val INFORMATION_RATIO = "informationRatio"
    const val VOLATILITY = "volatility"
    const val MAXIMUM_DRAWDOWN = "maximumDrawdown"

    fun minimumObservations(horizon: AnalysisHorizon): Int = when (horizon) {
        AnalysisHorizon.SHORT -> 60
        AnalysisHorizon.MEDIUM -> 240
        AnalysisHorizon.LONG -> 720
    }

    fun targetObservations(horizon: AnalysisHorizon): Int = when (horizon) {
        AnalysisHorizon.SHORT -> 63
        AnalysisHorizon.MEDIUM -> 252
        AnalysisHorizon.LONG -> 756
    }

    fun factors(horizon: AnalysisHorizon): List<RecommendationModelFactor> = when (horizon) {
        AnalysisHorizon.SHORT -> factors(horizon, 0.25, 0.25, 0.20, 0.10, 0.20)
        AnalysisHorizon.MEDIUM -> factors(horizon, 0.25, 0.25, 0.20, 0.10, 0.20)
        AnalysisHorizon.LONG -> factors(horizon, 0.20, 0.25, 0.20, 0.10, 0.25)
    }

    fun snapshot(): RecommendationModelSnapshot = RecommendationModelSnapshot(
        modelVersion = MODEL_VERSION,
        analyticsVersion = "performance-v1",
        formulaVersion = "winsorized-percentile-v1",
        benchmarkConvention = "csi300-forward-adjusted-v1",
        riskFreeRateConvention = "chinabond-government-yield-by-horizon-v1-with-assumed-zero-fallback",
        factors = AnalysisHorizon.entries.flatMap(::factors),
    )

    private fun factors(
        horizon: AnalysisHorizon,
        totalReturnWeight: Double,
        sharpeWeight: Double,
        informationRatioWeight: Double,
        volatilityWeight: Double,
        drawdownWeight: Double,
    ): List<RecommendationModelFactor> = listOf(
        RecommendationModelFactor(TOTAL_RETURN, horizon, totalReturnWeight, true),
        RecommendationModelFactor(SHARPE_RATIO, horizon, sharpeWeight, true),
        RecommendationModelFactor(INFORMATION_RATIO, horizon, informationRatioWeight, true),
        RecommendationModelFactor(VOLATILITY, horizon, volatilityWeight, false),
        RecommendationModelFactor(MAXIMUM_DRAWDOWN, horizon, drawdownWeight, false),
    )
}
