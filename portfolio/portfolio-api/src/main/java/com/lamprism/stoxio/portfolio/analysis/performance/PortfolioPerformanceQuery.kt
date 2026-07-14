package com.lamprism.stoxio.portfolio.analysis.performance

/**
 * Reads fixed-policy portfolio performance without persisting calculated results.
 *
 * @author RollW
 */
interface PortfolioPerformanceQuery {
    fun analyze(
        userId: Long,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
    ): PortfolioPerformanceSnapshot
}
