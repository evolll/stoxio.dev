package com.lamprism.stoxio.market.performance

/**
 * Pure deterministic analysis of instrument or portfolio return series.
 *
 * @author RollW
 */
interface PerformanceAnalytics {
    fun analyze(input: PerformanceAnalysisInput): PerformanceSnapshot
}
