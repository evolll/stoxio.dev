package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow

/**
 * Calculates candidate marginal risk from persisted portfolio and market return facts.
 *
 * @author RollW
 */
interface PortfolioCandidateRiskQuery {
    fun analyze(
        userId: Long,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
        candidateIds: List<InstrumentId>,
    ): PortfolioCandidateRiskSnapshot
}
