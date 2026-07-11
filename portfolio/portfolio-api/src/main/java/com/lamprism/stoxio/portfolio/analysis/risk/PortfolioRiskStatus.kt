package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Availability state of a portfolio risk result.
 *
 * @author RollW
 */
enum class PortfolioRiskStatus {
    AVAILABLE,
    INSUFFICIENT_HISTORY,
    FX_INCOMPLETE,
}
