package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.market.performance.TotalReturnSeries
import com.lamprism.stoxio.market.performance.TotalReturnSeriesProvider
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembler
import java.time.Clock
import java.time.LocalDate
import kotlin.math.sqrt
import org.springframework.stereotype.Component

/**
 * Estimates a fixed-weight candidate addition using cash-flow-correct portfolio returns.
 *
 * @author RollW
 */
@Component
class PortfolioCandidateRiskQueryImpl(
    private val returnSeriesAssembler: PortfolioReturnSeriesAssembler,
    private val totalReturnSeriesProvider: TotalReturnSeriesProvider,
    private val clock: Clock,
) : PortfolioCandidateRiskQuery {

    override fun analyze(
        userId: Long,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
        candidateIds: List<InstrumentId>,
    ): PortfolioCandidateRiskSnapshot {
        val uniqueIds = candidateIds.distinctBy(InstrumentId::canonical)
        require(uniqueIds.size <= MAXIMUM_CANDIDATE_COUNT) {
            "Candidate risk batch exceeds $MAXIMUM_CANDIDATE_COUNT instruments."
        }
        val endDate = LocalDate.now(clock)
        val startDate = endDate.minusDays(window.lookbackCalendarDays)
        val portfolio = returnSeriesAssembler.assemble(userId, displayCurrency.uppercase(), startDate, endDate)
        val portfolioReturns = portfolio.observations
            .takeLast(window.targetObservationCount)
            .associateBy(PerformanceObservation::date)
        val candidateSeries = totalReturnSeriesProvider.loadStored(
            instrumentIds = uniqueIds,
            startDate = startDate,
            endDate = endDate,
            adjustmentBasis = CandleAdjustmentBasis.TOTAL_RETURN,
        )
        return PortfolioCandidateRiskSnapshot(
            dataDate = portfolio.valuations.lastOrNull()?.date,
            window = window,
            candidateWeight = CANDIDATE_WEIGHT,
            impacts = candidateSeries.map { series -> impact(series, portfolioReturns) },
        )
    }

    private fun impact(
        series: TotalReturnSeries,
        portfolioReturns: Map<LocalDate, PerformanceObservation>,
    ): CandidateRiskImpact {
        if (series.status != TotalReturnSeriesStatus.AVAILABLE) {
            return unavailable(series.instrumentId, CandidateRiskImpactStatus.UNAVAILABLE)
        }
        val pairs = series.observations.mapNotNull { candidate ->
            val portfolio = portfolioReturns[candidate.date] ?: return@mapNotNull null
            ReturnPair(portfolio.returnValue, candidate.returnValue)
        }
        if (pairs.size < MINIMUM_COMMON_OBSERVATIONS) {
            return unavailable(
                series.instrumentId,
                CandidateRiskImpactStatus.INSUFFICIENT_HISTORY,
                pairs.size,
            )
        }
        val portfolioValues = pairs.map(ReturnPair::portfolio)
        val candidateValues = pairs.map(ReturnPair::candidate)
        val portfolioVariance = sampleVariance(portfolioValues)
        val candidateVariance = sampleVariance(candidateValues)
        if (portfolioVariance <= 0.0 || candidateVariance <= 0.0) {
            return unavailable(series.instrumentId, CandidateRiskImpactStatus.UNAVAILABLE, pairs.size)
        }
        val covariance = sampleCovariance(portfolioValues, candidateValues)
        val correlation = covariance / sqrt(portfolioVariance * candidateVariance)
        val retainedWeight = 1.0 - CANDIDATE_WEIGHT
        val combinedVariance = retainedWeight * retainedWeight * portfolioVariance +
                CANDIDATE_WEIGHT * CANDIDATE_WEIGHT * candidateVariance +
                2.0 * retainedWeight * CANDIDATE_WEIGHT * covariance
        val volatilityChange = (sqrt(combinedVariance.coerceAtLeast(0.0)) - sqrt(portfolioVariance)) *
                sqrt(ANNUALIZATION_FACTOR.toDouble())
        return CandidateRiskImpact(
            instrumentId = series.instrumentId.canonical,
            status = CandidateRiskImpactStatus.AVAILABLE,
            correlation = correlation.coerceIn(-1.0, 1.0),
            annualizedVolatilityChange = volatilityChange,
            commonObservationCount = pairs.size,
        )
    }

    private fun sampleVariance(values: List<Double>): Double {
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

    private fun unavailable(
        instrumentId: InstrumentId,
        status: CandidateRiskImpactStatus,
        commonObservationCount: Int = 0,
    ): CandidateRiskImpact = CandidateRiskImpact(
        instrumentId = instrumentId.canonical,
        status = status,
        commonObservationCount = commonObservationCount,
    )

    private data class ReturnPair(
        val portfolio: Double,
        val candidate: Double,
    )

    companion object {
        private const val MAXIMUM_CANDIDATE_COUNT = 200
        private const val MINIMUM_COMMON_OBSERVATIONS = 60
        private const val ANNUALIZATION_FACTOR = 252
        private const val CANDIDATE_WEIGHT = 0.05
    }
}
