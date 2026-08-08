package com.lamprism.stoxio.recommendation.scoring

import com.lamprism.stoxio.market.performance.PerformanceMetric
import com.lamprism.stoxio.market.performance.PerformanceMetricStatus
import com.lamprism.stoxio.market.performance.RiskFreeRateStatus
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationDataQuality
import com.lamprism.stoxio.recommendation.RecommendationEligibility
import com.lamprism.stoxio.recommendation.RecommendationFactorSnapshot
import com.lamprism.stoxio.recommendation.RecommendationModelFactor
import com.lamprism.stoxio.recommendation.RecommendationQualityDimension
import com.lamprism.stoxio.recommendation.RecommendationQualityDimensionName
import com.lamprism.stoxio.recommendation.RecommendationQualityStatus
import kotlin.math.floor
import org.springframework.stereotype.Component

/**
 * Scores eligible candidates with exact winsorized cross-sectional percentile ranks.
 *
 * @author RollW
 */
@Component
class RecommendationScorerImpl : RecommendationScorer {

    override fun score(
        horizon: AnalysisHorizon,
        candidates: List<RecommendationScoringCandidate>,
    ): RecommendationScoringResult {
        require(candidates.map { candidate -> candidate.instrumentId.canonical }.distinct().size == candidates.size) {
            "Recommendation scoring candidates must be unique."
        }
        val factors = RecommendationModelPolicy.factors(horizon)
        val requiredObservations = RecommendationModelPolicy.minimumObservations(horizon)
        val eligible = candidates.filter { candidate -> isEligible(candidate, factors, requiredObservations) }
        val normalizedByFactor = factors.associate { factor ->
            factor.name to normalize(eligible, factor)
        }
        val scored = eligible.map { candidate ->
            candidateSnapshot(
                candidate = candidate,
                horizon = horizon,
                rank = 0,
                factors = factors,
                normalizedByFactor = normalizedByFactor,
                requiredObservations = requiredObservations,
            )
        }.sortedWith(
            compareByDescending<RecommendationCandidateSnapshot> { candidate -> candidate.score }
                .thenBy { candidate -> candidate.instrumentId },
        ).mapIndexed { index, candidate -> candidate.copy(rank = index + 1) }

        val eligibleIds = eligible.mapTo(hashSetOf()) { candidate -> candidate.instrumentId.canonical }
        val ineligible = candidates
            .filterNot { candidate -> candidate.instrumentId.canonical in eligibleIds }
            .map { candidate ->
                candidateSnapshot(
                    candidate = candidate,
                    horizon = horizon,
                    rank = 0,
                    factors = factors,
                    normalizedByFactor = emptyMap(),
                    requiredObservations = requiredObservations,
                )
            }
            .sortedBy(RecommendationCandidateSnapshot::instrumentId)
        return RecommendationScoringResult(
            model = RecommendationModelPolicy.snapshot(),
            candidates = scored + ineligible,
        )
    }

    private fun isEligible(
        candidate: RecommendationScoringCandidate,
        factors: List<RecommendationModelFactor>,
        requiredObservations: Int,
    ): Boolean {
        if (candidate.performance.observationCount < requiredObservations) {
            return false
        }
        return factors.all { factor ->
            val metric = metric(candidate, factor.name)
            metric.status == PerformanceMetricStatus.AVAILABLE && metric.value?.isFinite() == true
        }
    }

    private fun normalize(
        candidates: List<RecommendationScoringCandidate>,
        factor: RecommendationModelFactor,
    ): Map<String, Double> {
        if (candidates.isEmpty()) {
            return emptyMap()
        }
        val orderedValues =
            candidates.map { candidate -> requireNotNull(metric(candidate, factor.name).value) }.sorted()
        val lowerBound = quantile(orderedValues, LOWER_WINSOR_PERCENTILE)
        val upperBound = quantile(orderedValues, UPPER_WINSOR_PERCENTILE)
        val ranked = candidates.map { candidate ->
            val rawValue = requireNotNull(metric(candidate, factor.name).value)
            RankedValue(candidate.instrumentId.canonical, rawValue.coerceIn(lowerBound, upperBound))
        }.sortedWith(compareBy(RankedValue::value, RankedValue::instrumentId))
        val result = HashMap<String, Double>(ranked.size)
        var start = 0
        while (start < ranked.size) {
            var end = start
            while (end + 1 < ranked.size && ranked[end + 1].value == ranked[start].value) {
                end += 1
            }
            val percentile = if (ranked.size == 1) {
                NEUTRAL_PERCENTILE
            } else {
                (start + end).toDouble() / 2.0 / (ranked.size - 1)
            }
            val directedPercentile = if (factor.higherIsBetter) percentile else 1.0 - percentile
            for (index in start..end) {
                result[ranked[index].instrumentId] = directedPercentile
            }
            start = end + 1
        }
        return result
    }

    private fun candidateSnapshot(
        candidate: RecommendationScoringCandidate,
        horizon: AnalysisHorizon,
        rank: Int,
        factors: List<RecommendationModelFactor>,
        normalizedByFactor: Map<String, Map<String, Double>>,
        requiredObservations: Int,
    ): RecommendationCandidateSnapshot {
        val factorSnapshots = factors.map { factor ->
            val metric = metric(candidate, factor.name)
            val normalizedScore = normalizedByFactor[factor.name]?.get(candidate.instrumentId.canonical)
            RecommendationFactorSnapshot(
                name = factor.name,
                rawValue = metric.value,
                normalizedScore = normalizedScore,
                contribution = normalizedScore?.let { score -> score * factor.weight * SCORE_SCALE },
                status = metric.status,
            )
        }
        val score = factorSnapshots.sumOf { factor -> factor.contribution ?: 0.0 }
        val eligible = factorSnapshots.all { factor -> factor.contribution != null } &&
                candidate.performance.observationCount >= requiredObservations
        return RecommendationCandidateSnapshot(
            instrumentId = candidate.instrumentId.canonical,
            instrumentName = candidate.instrumentName,
            category = candidate.category,
            horizon = horizon,
            rank = rank,
            score = score,
            recallReasons = candidate.recallReasons,
            performance = candidate.performance,
            factors = factorSnapshots,
            quality = quality(candidate, requiredObservations, eligible),
        )
    }

    private fun quality(
        candidate: RecommendationScoringCandidate,
        requiredObservations: Int,
        eligible: Boolean,
    ): RecommendationDataQuality {
        val actualObservations = candidate.performance.observationCount
        val priceStatus = when {
            candidate.seriesStatus != TotalReturnSeriesStatus.AVAILABLE -> RecommendationQualityStatus.UNAVAILABLE
            actualObservations >= requiredObservations -> RecommendationQualityStatus.AVAILABLE
            else -> RecommendationQualityStatus.PARTIAL
        }
        return RecommendationDataQuality(
            eligibility = if (eligible) RecommendationEligibility.DEGRADED else RecommendationEligibility.INELIGIBLE,
            dimensions = listOf(
                RecommendationQualityDimension(
                    name = RecommendationQualityDimensionName.PRICE_HISTORY,
                    status = priceStatus,
                    source = "candle:${candidate.adjustmentBasis.name}",
                    actualObservations = actualObservations,
                    requiredObservations = requiredObservations,
                    reason = when (priceStatus) {
                        RecommendationQualityStatus.UNAVAILABLE ->
                            "TOTAL_RETURN_SERIES_UNAVAILABLE"

                        RecommendationQualityStatus.PARTIAL -> "INSUFFICIENT_OBSERVATIONS"
                        else -> null
                    },
                ),
                RecommendationQualityDimension(
                    name = RecommendationQualityDimensionName.RISK_FREE_RATE,
                    status = if (candidate.performance.riskFreeRateStatus == RiskFreeRateStatus.PROVIDED) {
                        RecommendationQualityStatus.AVAILABLE
                    } else {
                        RecommendationQualityStatus.PARTIAL
                    },
                    source = if (candidate.performance.riskFreeRateStatus == RiskFreeRateStatus.PROVIDED) {
                        "chinabond-government-yield-curve"
                    } else {
                        "assumed-zero"
                    },
                    reason = if (candidate.performance.riskFreeRateStatus == RiskFreeRateStatus.PROVIDED) {
                        null
                    } else {
                        "RISK_FREE_RATE_ASSUMED_ZERO"
                    },
                ),
                RecommendationQualityDimension(
                    name = RecommendationQualityDimensionName.BENCHMARK,
                    status = if (candidate.benchmarkSeriesStatus == TotalReturnSeriesStatus.AVAILABLE) {
                        RecommendationQualityStatus.AVAILABLE
                    } else {
                        RecommendationQualityStatus.UNAVAILABLE
                    },
                    source = candidate.benchmarkInstrumentId.canonical,
                    reason = if (candidate.benchmarkSeriesStatus == TotalReturnSeriesStatus.AVAILABLE) {
                        null
                    } else {
                        "BENCHMARK_SERIES_UNAVAILABLE"
                    },
                ),
            ),
        )
    }

    private fun metric(
        candidate: RecommendationScoringCandidate,
        factorName: String,
    ): PerformanceMetric = when (factorName) {
        RecommendationModelPolicy.TOTAL_RETURN -> candidate.performance.totalReturn
        RecommendationModelPolicy.SHARPE_RATIO -> candidate.performance.sharpeRatio
        RecommendationModelPolicy.INFORMATION_RATIO -> candidate.performance.informationRatio
        RecommendationModelPolicy.VOLATILITY -> candidate.performance.volatility
        RecommendationModelPolicy.MAXIMUM_DRAWDOWN -> candidate.performance.drawdown.maximumDrawdown
        else -> error("Unknown recommendation factor: $factorName")
    }

    private fun quantile(
        sortedValues: List<Double>,
        percentile: Double,
    ): Double {
        val index = floor((sortedValues.size - 1) * percentile).toInt()
        return sortedValues[index]
    }

    private data class RankedValue(
        val instrumentId: String,
        val value: Double,
    )

    companion object {
        private const val LOWER_WINSOR_PERCENTILE = 0.05
        private const val UPPER_WINSOR_PERCENTILE = 0.95
        private const val NEUTRAL_PERCENTILE = 0.5
        private const val SCORE_SCALE = 100.0
    }
}
