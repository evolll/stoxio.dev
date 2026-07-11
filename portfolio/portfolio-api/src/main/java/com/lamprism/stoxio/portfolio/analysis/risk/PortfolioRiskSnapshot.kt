package com.lamprism.stoxio.portfolio.analysis.risk

import java.time.LocalDate

/**
 * Fixed-policy risk analysis for one portfolio.
 *
 * @author RollW
 */
data class PortfolioRiskSnapshot(
    val displayCurrency: String,
    val asOf: LocalDate?,
    val status: PortfolioRiskStatus,
    val warning: String?,
    val effectiveDays: Int,
    val annualizedVolatilityPercent: Double?,
    val maxDrawdownPercent: Double?,
    val sharpeRatio: Double?,
    val riskFreeRatePercent: Double,
    val riskFreeRateSource: String,
    val contributors: List<PortfolioRiskContributor>,
    val correlations: List<PortfolioCorrelation>,
)
