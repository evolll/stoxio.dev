package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * One instrument's contribution to a named risk perspective.
 *
 * @author RollW
 */
data class PortfolioRiskContributor(
    val instrumentId: String,
    val role: PortfolioRiskContributorRole,
    val valuePercent: Double,
)
