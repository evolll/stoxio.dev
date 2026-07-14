package com.lamprism.stoxio.portfolio.analysis.performance

/**
 * Aggregate availability of a portfolio performance result.
 *
 * @author RollW
 */
enum class PortfolioPerformanceStatus {
    AVAILABLE,
    FX_INCOMPLETE,
    INSUFFICIENT_HISTORY,
    NO_VALUATION,
}
