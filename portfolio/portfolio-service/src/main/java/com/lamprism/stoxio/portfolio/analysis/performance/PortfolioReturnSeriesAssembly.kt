package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.market.performance.PerformanceObservation
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Cash-flow-correct portfolio return inputs shared by performance and risk analysis.
 *
 * @author RollW
 */
data class PortfolioReturnSeriesAssembly(
    val valuations: List<ValuationPoint>,
    val cashFlows: List<CapitalCashFlow>,
    val observations: List<PerformanceObservation>,
    val riskObservations: List<RiskObservation>,
    val skippedFxValuationCount: Int,
    val skippedFxCashFlowCount: Int,
) {
    data class ValuationPoint(
        val date: LocalDate,
        val value: BigDecimal,
        val instrumentValues: Map<String, BigDecimal>,
    )

    data class CapitalCashFlow(
        val instrumentId: String,
        val date: LocalDate,
        val amount: BigDecimal,
        val remainingDayFraction: Double,
    )

    data class RiskObservation(
        val date: LocalDate,
        val portfolioReturn: Double,
        val instrumentReturns: Map<String, Double>,
        val instrumentContributionReturns: Map<String, Double>,
    )
}
