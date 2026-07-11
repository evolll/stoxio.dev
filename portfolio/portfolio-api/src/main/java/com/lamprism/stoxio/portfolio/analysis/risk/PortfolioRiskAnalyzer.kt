package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Reads fixed-policy historical risk metrics for a user's portfolio.
 *
 * @author RollW
 */
interface PortfolioRiskAnalyzer {
    fun analyze(userId: Long, displayCurrency: String): PortfolioRiskSnapshot
}
