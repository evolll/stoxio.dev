package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import java.time.LocalDate

/**
 * Marginal risk estimates calculated in one bounded persisted-data batch.
 *
 * @author RollW
 */
data class PortfolioCandidateRiskSnapshot(
    val dataDate: LocalDate?,
    val window: PortfolioPerformanceWindow,
    val candidateWeight: Double,
    val impacts: List<CandidateRiskImpact>,
)
