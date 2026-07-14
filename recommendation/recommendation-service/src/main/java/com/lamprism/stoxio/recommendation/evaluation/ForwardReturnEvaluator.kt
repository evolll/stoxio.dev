package com.lamprism.stoxio.recommendation.evaluation

import com.lamprism.stoxio.market.performance.PerformanceMetric
import com.lamprism.stoxio.market.performance.PerformanceMetricStatus
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.market.performance.TotalReturnSeries
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot
import java.time.LocalDate
import kotlin.math.min

/**
 * Calculates one point-in-time forward outcome from persisted total-return observations.
 *
 * @author RollW
 */
class ForwardReturnEvaluator {

    fun evaluate(
        instrumentId: String,
        horizon: AnalysisHorizon,
        maturityMonths: Int,
        recommendationDate: LocalDate,
        candidateSeries: TotalReturnSeries,
        benchmarkSeries: TotalReturnSeries,
    ): RecommendationEvaluationSnapshot? {
        if (candidateSeries.status != TotalReturnSeriesStatus.AVAILABLE) {
            return null
        }
        val targetDate = recommendationDate.plusMonths(maturityMonths.toLong())
        val observations = candidateSeries.observations.filter { observation ->
            observation.date.isAfter(recommendationDate)
        }
        val evaluatedDate = observations.firstOrNull { observation -> !observation.date.isBefore(targetDate) }?.date
            ?: return null
        val maturedObservations = observations.takeWhile { observation -> !observation.date.isAfter(evaluatedDate) }
        val absoluteReturn = compound(maturedObservations) ?: return null
        val maximumAdverseExcursion = maximumAdverseExcursion(maturedObservations) ?: return null
        val benchmarkReturn = if (benchmarkSeries.status == TotalReturnSeriesStatus.AVAILABLE) {
            compound(benchmarkSeries.observations.filter { observation ->
                observation.date.isAfter(recommendationDate) && !observation.date.isAfter(evaluatedDate)
            })
        } else {
            null
        }
        return RecommendationEvaluationSnapshot(
            instrumentId = instrumentId,
            horizon = horizon,
            maturityMonths = maturityMonths,
            evaluatedDate = evaluatedDate,
            absoluteReturn = available(absoluteReturn),
            excessReturn = benchmarkReturn?.let { value -> available(absoluteReturn - value) }
                ?: PerformanceMetric(status = PerformanceMetricStatus.MISSING_BENCHMARK),
            maximumAdverseExcursion = available(maximumAdverseExcursion),
        )
    }

    private fun compound(observations: List<PerformanceObservation>): Double? {
        if (observations.isEmpty()) {
            return null
        }
        var wealth = 1.0
        for (observation in observations) {
            wealth *= 1.0 + observation.returnValue
            if (!wealth.isFinite() || wealth < 0.0) {
                return null
            }
        }
        return wealth - 1.0
    }

    private fun maximumAdverseExcursion(observations: List<PerformanceObservation>): Double? {
        if (observations.isEmpty()) {
            return null
        }
        var wealth = 1.0
        var minimumReturn = 0.0
        for (observation in observations) {
            wealth *= 1.0 + observation.returnValue
            if (!wealth.isFinite() || wealth < 0.0) {
                return null
            }
            minimumReturn = min(minimumReturn, wealth - 1.0)
        }
        return minimumReturn
    }

    private fun available(value: Double): PerformanceMetric =
        PerformanceMetric(value = value, status = PerformanceMetricStatus.AVAILABLE)
}
