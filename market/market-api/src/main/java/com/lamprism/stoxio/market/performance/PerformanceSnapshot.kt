package com.lamprism.stoxio.market.performance

import java.time.LocalDate

/**
 * Complete exact performance analysis for one return series and window.
 *
 * @author RollW
 */
data class PerformanceSnapshot(
    val observationCount: Int = 0,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val annualizationFactor: Int = 252,
    val riskFreeRateStatus: RiskFreeRateStatus = RiskFreeRateStatus.UNAVAILABLE,
    val totalReturn: PerformanceMetric = PerformanceMetric(),
    val annualizedReturn: PerformanceMetric = PerformanceMetric(),
    val volatility: PerformanceMetric = PerformanceMetric(),
    val sharpeRatio: PerformanceMetric = PerformanceMetric(),
    val sortinoRatio: PerformanceMetric = PerformanceMetric(),
    val drawdown: DrawdownSnapshot = DrawdownSnapshot(),
    val calmarRatio: PerformanceMetric = PerformanceMetric(),
    val alpha: PerformanceMetric = PerformanceMetric(),
    val beta: PerformanceMetric = PerformanceMetric(),
    val informationRatio: PerformanceMetric = PerformanceMetric(),
    val valueAtRisk95: PerformanceMetric = PerformanceMetric(),
    val conditionalValueAtRisk95: PerformanceMetric = PerformanceMetric(),
)
