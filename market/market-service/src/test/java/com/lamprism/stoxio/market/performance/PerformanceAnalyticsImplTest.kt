package com.lamprism.stoxio.market.performance

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Golden tests for deterministic performance and risk calculations.
 *
 * @author RollW
 */
class PerformanceAnalyticsImplTest {

    private val analytics = PerformanceAnalyticsImpl()

    @Test
    fun `calculates geometric return and zero variance states`() {
        val snapshot = analytics.analyze(
            input(
                assetReturns = listOf(0.01, 0.01, 0.01),
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
            ),
        )

        assertMetricEquals(0.030301, snapshot.totalReturn)
        assertMetricEquals(0.0, snapshot.volatility)
        assertEquals(PerformanceMetricStatus.ZERO_VARIANCE, snapshot.sharpeRatio.status)
        assertMetricEquals(0.0, snapshot.drawdown.maximumDrawdown)
        assertEquals(PerformanceMetricStatus.ZERO_VARIANCE, snapshot.calmarRatio.status)
    }

    @Test
    fun `tracks drawdown peak trough and recovery`() {
        val snapshot = analytics.analyze(
            input(
                assetReturns = listOf(0.10, -0.20, 0.25),
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
            ),
        )

        assertMetricEquals(0.20, snapshot.drawdown.maximumDrawdown)
        assertEquals(BASE_DATE, snapshot.drawdown.peakDate)
        assertEquals(BASE_DATE.plusDays(1), snapshot.drawdown.troughDate)
        assertEquals(BASE_DATE.plusDays(2), snapshot.drawdown.recoveryDate)
        assertEquals(2, snapshot.drawdown.durationObservations)
    }

    @Test
    fun `calculates beta and annualized Jensen alpha`() {
        val benchmarkReturns = listOf(0.01, -0.01, 0.02, -0.02)
        val assetReturns = benchmarkReturns.map { benchmark -> 0.001 + 2.0 * benchmark }
        val snapshot = analytics.analyze(
            input(
                assetReturns = assetReturns,
                benchmarkReturns = benchmarkReturns,
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
            ),
        )

        assertMetricEquals(2.0, snapshot.beta)
        assertMetricEquals(0.252, snapshot.alpha)
        assertEquals(PerformanceMetricStatus.AVAILABLE, snapshot.informationRatio.status)
    }

    @Test
    fun `rejects duplicate observation dates`() {
        val duplicateDate = BASE_DATE
        val snapshot = analytics.analyze(
            PerformanceAnalysisInput(
                returns = listOf(
                    PerformanceObservation(duplicateDate, 0.01),
                    PerformanceObservation(duplicateDate, 0.02),
                ),
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
            ),
        )

        assertEquals(PerformanceMetricStatus.INVALID_INPUT, snapshot.totalReturn.status)
        assertNull(snapshot.totalReturn.value)
    }

    @Test
    fun `requires risk free observations when marked provided`() {
        val snapshot = analytics.analyze(
            input(
                assetReturns = listOf(0.01, -0.01, 0.02),
                benchmarkReturns = listOf(0.005, -0.005, 0.01),
                riskFreeRateStatus = RiskFreeRateStatus.PROVIDED,
            ),
        )

        assertEquals(PerformanceMetricStatus.MISSING_RISK_FREE_RATE, snapshot.sharpeRatio.status)
        assertEquals(PerformanceMetricStatus.MISSING_RISK_FREE_RATE, snapshot.alpha.status)
    }

    private fun input(
        assetReturns: List<Double>,
        benchmarkReturns: List<Double> = emptyList(),
        riskFreeRateStatus: RiskFreeRateStatus,
    ): PerformanceAnalysisInput = PerformanceAnalysisInput(
        returns = observations(assetReturns),
        benchmarkReturns = observations(benchmarkReturns),
        riskFreeRateStatus = riskFreeRateStatus,
    )

    private fun observations(values: List<Double>): List<PerformanceObservation> =
        values.mapIndexed { index, value -> PerformanceObservation(BASE_DATE.plusDays(index.toLong()), value) }

    private fun assertMetricEquals(expected: Double, metric: PerformanceMetric) {
        assertEquals(PerformanceMetricStatus.AVAILABLE, metric.status)
        assertEquals(expected, metric.value ?: Double.NaN, ABSOLUTE_TOLERANCE)
    }

    companion object {
        private val BASE_DATE: LocalDate = LocalDate.of(2026, 1, 2)
        private const val ABSOLUTE_TOLERANCE = 1.0e-10
    }
}
