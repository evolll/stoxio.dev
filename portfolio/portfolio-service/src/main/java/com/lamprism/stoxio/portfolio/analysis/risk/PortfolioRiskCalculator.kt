package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.market.performance.DrawdownSnapshot
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.RiskObservation
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.ValuationPoint
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Calculates weighted portfolio risk contributions and held-asset correlations.
 *
 * @author RollW
 */
class PortfolioRiskCalculator {

    fun contributors(
        observations: List<RiskObservation>,
        latestValuation: ValuationPoint?,
        drawdown: DrawdownSnapshot,
    ): List<PortfolioRiskContributor> {
        return concentrationContributors(latestValuation) +
                volatilityContributors(observations) +
                drawdownContributors(observations, drawdown)
    }

    fun correlations(
        observations: List<RiskObservation>,
        latestValuation: ValuationPoint?,
    ): List<PortfolioCorrelation> {
        val instrumentIds = latestValuation?.instrumentValues?.entries.orEmpty()
            .asSequence()
            .filter { entry -> entry.value.signum() > 0 }
            .sortedByDescending { entry -> entry.value }
            .take(MAXIMUM_CORRELATION_INSTRUMENTS)
            .map { entry -> entry.key }
            .toList()
        val result = mutableListOf<PortfolioCorrelation>()
        for (firstIndex in instrumentIds.indices) {
            for (secondIndex in firstIndex + 1 until instrumentIds.size) {
                val firstId = instrumentIds[firstIndex]
                val secondId = instrumentIds[secondIndex]
                val pairs = observations.mapNotNull { observation ->
                    val first = observation.instrumentReturns[firstId]
                    val second = observation.instrumentReturns[secondId]
                    if (first == null || second == null) null else ReturnPair(first, second)
                }
                if (pairs.size < MINIMUM_COMMON_OBSERVATIONS) {
                    continue
                }
                val correlation = correlation(pairs) ?: continue
                result.add(PortfolioCorrelation(firstId, secondId, correlation, pairs.size))
            }
        }
        return result
    }

    private fun concentrationContributors(latestValuation: ValuationPoint?): List<PortfolioRiskContributor> {
        if (latestValuation == null || latestValuation.value.signum() <= 0) {
            return emptyList()
        }
        return latestValuation.instrumentValues.entries.asSequence()
            .filter { entry -> entry.value.signum() > 0 }
            .sortedByDescending { entry -> entry.value }
            .take(MAXIMUM_CONTRIBUTORS_PER_ROLE)
            .map { entry ->
                PortfolioRiskContributor(
                    instrumentId = entry.key,
                    role = PortfolioRiskContributorRole.CONCENTRATION,
                    valuePercent = entry.value.divide(
                        latestValuation.value,
                        CALCULATION_SCALE,
                        RoundingMode.HALF_UP,
                    ).toDouble() * PERCENT_SCALE,
                )
            }
            .toList()
    }

    private fun volatilityContributors(observations: List<RiskObservation>): List<PortfolioRiskContributor> {
        if (observations.size < MINIMUM_COMMON_OBSERVATIONS) {
            return emptyList()
        }
        val portfolioReturns = observations.map(RiskObservation::portfolioReturn)
        val portfolioVariance = sampleVariance(portfolioReturns)
        if (portfolioVariance <= 0.0) {
            return emptyList()
        }
        val instrumentIds = observations.flatMap { observation -> observation.instrumentContributionReturns.keys }
            .distinct()
        return instrumentIds.asSequence()
            .map { instrumentId ->
                val contributions = observations.map { observation ->
                    observation.instrumentContributionReturns.getOrDefault(instrumentId, 0.0)
                }
                PortfolioRiskContributor(
                    instrumentId = instrumentId,
                    role = PortfolioRiskContributorRole.VOLATILITY,
                    valuePercent = sampleCovariance(
                        contributions,
                        portfolioReturns
                    ) / portfolioVariance * PERCENT_SCALE,
                )
            }
            .sortedByDescending { contributor -> abs(contributor.valuePercent) }
            .take(MAXIMUM_CONTRIBUTORS_PER_ROLE)
            .toList()
    }

    private fun drawdownContributors(
        observations: List<RiskObservation>,
        drawdown: DrawdownSnapshot,
    ): List<PortfolioRiskContributor> {
        val peakDate = drawdown.peakDate ?: return emptyList()
        val troughDate = drawdown.troughDate ?: return emptyList()
        val drawdownObservations = observations.filter { observation ->
            observation.date.isAfter(peakDate) && !observation.date.isAfter(troughDate)
        }
        if (drawdownObservations.isEmpty()) {
            return emptyList()
        }
        val contributions = hashMapOf<String, Double>()
        var wealth = 1.0
        for (observation in drawdownObservations) {
            for ((instrumentId, contributionReturn) in observation.instrumentContributionReturns) {
                contributions[instrumentId] = contributions.getOrDefault(instrumentId, 0.0) +
                        wealth * contributionReturn
            }
            wealth *= 1.0 + observation.portfolioReturn
        }
        return contributions.entries.asSequence()
            .filter { entry -> entry.value < 0.0 }
            .sortedBy { entry -> entry.value }
            .take(MAXIMUM_CONTRIBUTORS_PER_ROLE)
            .map { entry ->
                PortfolioRiskContributor(
                    instrumentId = entry.key,
                    role = PortfolioRiskContributorRole.DRAWDOWN,
                    valuePercent = entry.value * PERCENT_SCALE,
                )
            }
            .toList()
    }

    private fun sampleVariance(values: List<Double>): Double {
        if (values.size < 2) {
            return 0.0
        }
        val average = values.average()
        return values.sumOf { value -> (value - average) * (value - average) } / (values.size - 1)
    }

    private fun sampleCovariance(first: List<Double>, second: List<Double>): Double {
        val firstAverage = first.average()
        val secondAverage = second.average()
        var covariance = 0.0
        for (index in first.indices) {
            covariance += (first[index] - firstAverage) * (second[index] - secondAverage)
        }
        return covariance / (first.size - 1)
    }

    private fun correlation(pairs: List<ReturnPair>): Double? {
        val firstAverage = pairs.map(ReturnPair::first).average()
        val secondAverage = pairs.map(ReturnPair::second).average()
        var covariance = 0.0
        var firstVariance = 0.0
        var secondVariance = 0.0
        for (pair in pairs) {
            val firstDistance = pair.first - firstAverage
            val secondDistance = pair.second - secondAverage
            covariance += firstDistance * secondDistance
            firstVariance += firstDistance * firstDistance
            secondVariance += secondDistance * secondDistance
        }
        val denominator = sqrt(firstVariance * secondVariance)
        return if (denominator == 0.0) null else covariance / denominator
    }

    private data class ReturnPair(
        val first: Double,
        val second: Double,
    )

    companion object {
        private const val MINIMUM_COMMON_OBSERVATIONS = 60
        private const val MAXIMUM_CONTRIBUTORS_PER_ROLE = 3
        private const val MAXIMUM_CORRELATION_INSTRUMENTS = 20
        private const val CALCULATION_SCALE = 10
        private const val PERCENT_SCALE = 100.0
    }
}
