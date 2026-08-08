package com.lamprism.stoxio.market.performance

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import org.springframework.stereotype.Component

/**
 * Exact deterministic implementation of common performance and risk metrics.
 *
 * @author RollW
 */
@Component
class PerformanceAnalyticsImpl : PerformanceAnalytics {

    override fun analyze(input: PerformanceAnalysisInput): PerformanceSnapshot {
        if (input.returns.isEmpty()) {
            return emptySnapshot(input)
        }
        if (!isValidSeries(input.returns) ||
            !isValidSeries(input.benchmarkReturns) ||
            !isValidSeries(input.riskFreeReturns)
        ) {
            return invalidSnapshot(input)
        }

        val basicMetrics = calculateBasicMetrics(input)
        val relativeMetrics = calculateRelativeMetrics(input)
        return PerformanceSnapshot(
            observationCount = input.returns.size,
            startDate = input.returns.first().date,
            endDate = input.returns.last().date,
            annualizationFactor = input.annualizationFactor,
            riskFreeRateStatus = input.riskFreeRateStatus,
            totalReturn = basicMetrics.totalReturn,
            annualizedReturn = basicMetrics.annualizedReturn,
            volatility = basicMetrics.volatility,
            sharpeRatio = calculateSharpeRatio(input),
            sortinoRatio = basicMetrics.sortinoRatio,
            drawdown = basicMetrics.drawdown,
            calmarRatio = calculateCalmarRatio(basicMetrics),
            alpha = relativeMetrics.alpha,
            beta = relativeMetrics.beta,
            informationRatio = relativeMetrics.informationRatio,
            valueAtRisk95 = basicMetrics.valueAtRisk95,
            conditionalValueAtRisk95 = basicMetrics.conditionalValueAtRisk95,
        )
    }

    private fun isValidSeries(series: List<PerformanceObservation>): Boolean {
        var previousDate: LocalDate? = null
        for (observation in series) {
            if (!observation.returnValue.isFinite() || observation.returnValue < -1.0) {
                return false
            }
            if (previousDate != null && !observation.date.isAfter(previousDate)) {
                return false
            }
            previousDate = observation.date
        }
        return true
    }

    private fun calculateBasicMetrics(input: PerformanceAnalysisInput): BasicMetrics {
        val moments = RunningMoments()
        val drawdownTracker = DrawdownTracker()
        var wealth = 1.0
        var downsideSquares = 0.0
        input.returns.forEachIndexed { index, observation ->
            moments.add(observation.returnValue)
            val downsideReturn = min(0.0, observation.returnValue - input.minimumAcceptableReturn)
            downsideSquares += downsideReturn * downsideReturn
            wealth *= 1.0 + observation.returnValue
            drawdownTracker.add(index, observation.date, wealth)
        }
        if (!wealth.isFinite()) {
            return BasicMetrics.invalid()
        }

        val totalReturn = available(wealth - 1.0)
        val annualizedReturn = available(wealth.pow(input.annualizationFactor.toDouble() / input.returns.size) - 1.0)
        val volatility = annualizedVolatility(moments, input.annualizationFactor)
        val downsideDeviation = sqrt(downsideSquares / input.returns.size)
        val sortinoRatio = if (downsideDeviation <= ZERO_TOLERANCE) {
            unavailable(PerformanceMetricStatus.ZERO_VARIANCE)
        } else {
            available(
                (moments.mean - input.minimumAcceptableReturn) /
                        downsideDeviation * sqrt(input.annualizationFactor.toDouble()),
            )
        }
        val sortedReturns = input.returns.map { it.returnValue }.sorted()
        val quantileIndex = max(0, ceil(VALUE_AT_RISK_TAIL * sortedReturns.size).toInt() - 1)
        val tailThreshold = sortedReturns[quantileIndex]
        val tailReturns = sortedReturns.takeWhile { it <= tailThreshold }
        val valueAtRisk95 = available(max(0.0, -tailThreshold))
        val conditionalValueAtRisk95 = available(max(0.0, -tailReturns.average()))
        return BasicMetrics(
            totalReturn = totalReturn,
            annualizedReturn = annualizedReturn,
            volatility = volatility,
            sortinoRatio = sortinoRatio,
            drawdown = drawdownTracker.snapshot(input.returns.lastIndex),
            valueAtRisk95 = valueAtRisk95,
            conditionalValueAtRisk95 = conditionalValueAtRisk95,
        )
    }

    private fun annualizedVolatility(
        moments: RunningMoments,
        annualizationFactor: Int,
    ): PerformanceMetric {
        val variance = moments.sampleVariance()
            ?: return unavailable(PerformanceMetricStatus.INSUFFICIENT_DATA)
        return available(sqrt(max(0.0, variance)) * sqrt(annualizationFactor.toDouble()))
    }

    private fun calculateSharpeRatio(input: PerformanceAnalysisInput): PerformanceMetric {
        val excessReturns = when (input.riskFreeRateStatus) {
            RiskFreeRateStatus.ASSUMED_ZERO -> input.returns.map { it.returnValue }
            RiskFreeRateStatus.UNAVAILABLE -> return unavailable(PerformanceMetricStatus.MISSING_RISK_FREE_RATE)
            RiskFreeRateStatus.PROVIDED -> alignedExcessReturns(input)
                ?: return unavailable(PerformanceMetricStatus.MISSING_RISK_FREE_RATE)
        }
        if (excessReturns.size < 2) {
            return unavailable(PerformanceMetricStatus.INSUFFICIENT_DATA)
        }
        val moments = RunningMoments()
        excessReturns.forEach(moments::add)
        val standardDeviation = sqrt(max(0.0, moments.sampleVariance() ?: 0.0))
        if (standardDeviation <= ZERO_TOLERANCE) {
            return unavailable(PerformanceMetricStatus.ZERO_VARIANCE)
        }
        return available(moments.mean / standardDeviation * sqrt(input.annualizationFactor.toDouble()))
    }

    private fun alignedExcessReturns(input: PerformanceAnalysisInput): List<Double>? {
        if (input.riskFreeReturns.size != input.returns.size) {
            return null
        }
        val riskFreeByDate = input.riskFreeReturns.associateBy { it.date }
        val excessReturns = input.returns.mapNotNull { observation ->
            riskFreeByDate[observation.date]?.let { riskFree -> observation.returnValue - riskFree.returnValue }
        }
        return excessReturns.takeIf { it.size == input.returns.size }
    }

    private fun calculateCalmarRatio(basicMetrics: BasicMetrics): PerformanceMetric {
        val annualizedReturn = basicMetrics.annualizedReturn.value
            ?: return unavailable(basicMetrics.annualizedReturn.status)
        val maximumDrawdown = basicMetrics.drawdown.maximumDrawdown.value
            ?: return unavailable(basicMetrics.drawdown.maximumDrawdown.status)
        if (maximumDrawdown <= ZERO_TOLERANCE) {
            return unavailable(PerformanceMetricStatus.ZERO_VARIANCE)
        }
        return available(annualizedReturn / maximumDrawdown)
    }

    private fun calculateRelativeMetrics(input: PerformanceAnalysisInput): RelativeMetrics {
        if (input.benchmarkReturns.isEmpty()) {
            return RelativeMetrics.missingBenchmark()
        }
        val benchmarkByDate = input.benchmarkReturns.associateBy { it.date }
        val alignedReturns = input.returns.mapNotNull { observation ->
            benchmarkByDate[observation.date]?.let { benchmark ->
                AlignedReturn(observation.date, observation.returnValue, benchmark.returnValue)
            }
        }
        if (alignedReturns.size < 2) {
            return RelativeMetrics.missingBenchmark()
        }

        val moments = RunningBivariateMoments()
        val activeMoments = RunningMoments()
        alignedReturns.forEach { aligned ->
            moments.add(aligned.assetReturn, aligned.benchmarkReturn)
            activeMoments.add(aligned.assetReturn - aligned.benchmarkReturn)
        }
        val benchmarkVariance = moments.sampleYVariance()
        val beta = if (benchmarkVariance == null || benchmarkVariance <= ZERO_TOLERANCE) {
            unavailable(PerformanceMetricStatus.ZERO_VARIANCE)
        } else {
            available((moments.sampleCovariance() ?: 0.0) / benchmarkVariance)
        }
        val informationRatio = ratioFromMoments(activeMoments, input.annualizationFactor)
        val alpha = calculateAlpha(input, alignedReturns, beta)
        return RelativeMetrics(alpha, beta, informationRatio)
    }

    private fun calculateAlpha(
        input: PerformanceAnalysisInput,
        alignedReturns: List<AlignedReturn>,
        beta: PerformanceMetric,
    ): PerformanceMetric {
        val betaValue = beta.value ?: return unavailable(beta.status)
        val riskFreeByDate = when (input.riskFreeRateStatus) {
            RiskFreeRateStatus.ASSUMED_ZERO -> emptyMap()
            RiskFreeRateStatus.UNAVAILABLE -> return unavailable(PerformanceMetricStatus.MISSING_RISK_FREE_RATE)
            RiskFreeRateStatus.PROVIDED -> input.riskFreeReturns.associateBy { it.date }
        }
        val alphaMoments = RunningMoments()
        for (aligned in alignedReturns) {
            val riskFreeReturn = if (input.riskFreeRateStatus == RiskFreeRateStatus.ASSUMED_ZERO) {
                0.0
            } else {
                riskFreeByDate[aligned.date]?.returnValue
                    ?: return unavailable(PerformanceMetricStatus.MISSING_RISK_FREE_RATE)
            }
            alphaMoments.add(
                aligned.assetReturn -
                        (riskFreeReturn + betaValue * (aligned.benchmarkReturn - riskFreeReturn)),
            )
        }
        return available(alphaMoments.mean * input.annualizationFactor)
    }

    private fun ratioFromMoments(
        moments: RunningMoments,
        annualizationFactor: Int,
    ): PerformanceMetric {
        val variance = moments.sampleVariance()
            ?: return unavailable(PerformanceMetricStatus.INSUFFICIENT_DATA)
        val standardDeviation = sqrt(max(0.0, variance))
        if (standardDeviation <= ZERO_TOLERANCE) {
            return unavailable(PerformanceMetricStatus.ZERO_VARIANCE)
        }
        return available(moments.mean / standardDeviation * sqrt(annualizationFactor.toDouble()))
    }

    private fun emptySnapshot(input: PerformanceAnalysisInput): PerformanceSnapshot = PerformanceSnapshot(
        annualizationFactor = input.annualizationFactor,
        riskFreeRateStatus = input.riskFreeRateStatus,
    )

    private fun invalidSnapshot(input: PerformanceAnalysisInput): PerformanceSnapshot {
        val invalid = unavailable(PerformanceMetricStatus.INVALID_INPUT)
        return PerformanceSnapshot(
            observationCount = input.returns.size,
            startDate = input.returns.firstOrNull()?.date,
            endDate = input.returns.lastOrNull()?.date,
            annualizationFactor = input.annualizationFactor,
            riskFreeRateStatus = input.riskFreeRateStatus,
            totalReturn = invalid,
            annualizedReturn = invalid,
            volatility = invalid,
            sharpeRatio = invalid,
            sortinoRatio = invalid,
            drawdown = DrawdownSnapshot(maximumDrawdown = invalid),
            calmarRatio = invalid,
            alpha = invalid,
            beta = invalid,
            informationRatio = invalid,
            valueAtRisk95 = invalid,
            conditionalValueAtRisk95 = invalid,
        )
    }

    private fun available(value: Double): PerformanceMetric {
        if (!value.isFinite()) {
            return unavailable(PerformanceMetricStatus.INVALID_INPUT)
        }
        return PerformanceMetric(value, PerformanceMetricStatus.AVAILABLE)
    }

    private fun unavailable(status: PerformanceMetricStatus): PerformanceMetric = PerformanceMetric(status = status)

    private class RunningMoments {
        var count: Int = 0
            private set
        var mean: Double = 0.0
            private set
        private var squaredDeviationSum: Double = 0.0

        fun add(value: Double) {
            count += 1
            val delta = value - mean
            mean += delta / count
            squaredDeviationSum += delta * (value - mean)
        }

        fun sampleVariance(): Double? =
            if (count < 2) {
                null
            } else {
                squaredDeviationSum / (count - 1)
            }
    }

    private class RunningBivariateMoments {
        private var count: Int = 0
        private var meanX: Double = 0.0
        private var meanY: Double = 0.0
        private var coMoment: Double = 0.0
        private var ySquaredDeviationSum: Double = 0.0

        fun add(x: Double, y: Double) {
            count += 1
            val deltaX = x - meanX
            val deltaY = y - meanY
            meanX += deltaX / count
            meanY += deltaY / count
            coMoment += deltaX * (y - meanY)
            ySquaredDeviationSum += deltaY * (y - meanY)
        }

        fun sampleCovariance(): Double? =
            if (count < 2) {
                null
            } else {
                coMoment / (count - 1)
            }

        fun sampleYVariance(): Double? =
            if (count < 2) {
                null
            } else {
                ySquaredDeviationSum / (count - 1)
            }
    }

    private class DrawdownTracker {
        private var peakWealth: Double = 1.0
        private var peakDate: LocalDate? = null
        private var peakIndex: Int = -1
        private var maximumDrawdown: Double = 0.0
        private var maximumDrawdownPeakDate: LocalDate? = null
        private var maximumDrawdownPeakIndex: Int = -1
        private var troughDate: LocalDate? = null
        private var troughIndex: Int = -1
        private var recoveryDate: LocalDate? = null
        private var recoveryIndex: Int? = null

        fun add(index: Int, date: LocalDate, wealth: Double) {
            if (maximumDrawdown > 0.0 && recoveryDate == null && index > troughIndex && wealth >= peakWealth) {
                recoveryDate = date
                recoveryIndex = index
            }
            if (wealth > peakWealth) {
                peakWealth = wealth
                peakDate = date
                peakIndex = index
                return
            }
            if (peakWealth <= 0.0) {
                return
            }
            val drawdown = (peakWealth - wealth) / peakWealth
            if (drawdown > maximumDrawdown) {
                maximumDrawdown = drawdown
                maximumDrawdownPeakDate = peakDate
                maximumDrawdownPeakIndex = peakIndex
                troughDate = date
                troughIndex = index
                recoveryDate = null
                recoveryIndex = null
            }
        }

        fun snapshot(lastIndex: Int): DrawdownSnapshot {
            if (maximumDrawdown <= 0.0) {
                return DrawdownSnapshot(
                    maximumDrawdown = PerformanceMetric(0.0, PerformanceMetricStatus.AVAILABLE),
                    durationObservations = 0,
                )
            }
            val endIndex = recoveryIndex ?: lastIndex
            return DrawdownSnapshot(
                maximumDrawdown = PerformanceMetric(maximumDrawdown, PerformanceMetricStatus.AVAILABLE),
                peakDate = maximumDrawdownPeakDate,
                troughDate = troughDate,
                recoveryDate = recoveryDate,
                durationObservations = endIndex - maximumDrawdownPeakIndex,
            )
        }
    }

    private data class BasicMetrics(
        val totalReturn: PerformanceMetric,
        val annualizedReturn: PerformanceMetric,
        val volatility: PerformanceMetric,
        val sortinoRatio: PerformanceMetric,
        val drawdown: DrawdownSnapshot,
        val valueAtRisk95: PerformanceMetric,
        val conditionalValueAtRisk95: PerformanceMetric,
    ) {
        companion object {
            fun invalid(): BasicMetrics {
                val invalid = PerformanceMetric(status = PerformanceMetricStatus.INVALID_INPUT)
                return BasicMetrics(
                    totalReturn = invalid,
                    annualizedReturn = invalid,
                    volatility = invalid,
                    sortinoRatio = invalid,
                    drawdown = DrawdownSnapshot(maximumDrawdown = invalid),
                    valueAtRisk95 = invalid,
                    conditionalValueAtRisk95 = invalid,
                )
            }
        }
    }

    private data class RelativeMetrics(
        val alpha: PerformanceMetric,
        val beta: PerformanceMetric,
        val informationRatio: PerformanceMetric,
    ) {
        companion object {
            fun missingBenchmark(): RelativeMetrics {
                val missing = PerformanceMetric(status = PerformanceMetricStatus.MISSING_BENCHMARK)
                return RelativeMetrics(missing, missing, missing)
            }
        }
    }

    private data class AlignedReturn(
        val date: LocalDate,
        val assetReturn: Double,
        val benchmarkReturn: Double,
    )

    companion object {
        private const val VALUE_AT_RISK_TAIL = 0.05
        private const val ZERO_TOLERANCE = 1.0e-15
    }
}
