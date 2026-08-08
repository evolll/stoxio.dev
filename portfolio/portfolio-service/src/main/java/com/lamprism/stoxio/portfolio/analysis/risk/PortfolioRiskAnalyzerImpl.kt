package com.lamprism.stoxio.portfolio.analysis.risk

import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceQuery
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceSnapshot
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceStatus
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import org.springframework.stereotype.Service

/**
 * Adapts the unified cash-flow-correct performance result to the legacy risk read boundary.
 *
 * @author RollW
 */
@Service
class PortfolioRiskAnalyzerImpl(
    private val portfolioPerformanceQuery: PortfolioPerformanceQuery,
) : PortfolioRiskAnalyzer {

    override fun analyze(userId: Long, displayCurrency: String): PortfolioRiskSnapshot {
        val snapshot = portfolioPerformanceQuery.analyze(
            userId = userId,
            displayCurrency = displayCurrency,
            window = PortfolioPerformanceWindow.ONE_YEAR,
        )
        return PortfolioRiskSnapshot(
            displayCurrency = snapshot.displayCurrency,
            asOf = snapshot.dataDate,
            status = riskStatus(snapshot.status),
            warning = warning(snapshot),
            effectiveDays = snapshot.performance.observationCount,
            annualizedVolatilityPercent = snapshot.performance.volatility.value?.times(PERCENT_SCALE),
            maxDrawdownPercent = snapshot.performance.drawdown.maximumDrawdown.value?.times(PERCENT_SCALE),
            sharpeRatio = snapshot.performance.sharpeRatio.value,
            riskFreeRateStatus = snapshot.performance.riskFreeRateStatus,
            contributors = snapshot.riskContributors,
            correlations = snapshot.correlations,
        )
    }

    private fun riskStatus(status: PortfolioPerformanceStatus): PortfolioRiskStatus = when (status) {
        PortfolioPerformanceStatus.AVAILABLE -> PortfolioRiskStatus.AVAILABLE
        PortfolioPerformanceStatus.FX_INCOMPLETE -> PortfolioRiskStatus.FX_INCOMPLETE
        PortfolioPerformanceStatus.INSUFFICIENT_HISTORY,
        PortfolioPerformanceStatus.NO_VALUATION -> PortfolioRiskStatus.INSUFFICIENT_HISTORY
    }

    private fun warning(snapshot: PortfolioPerformanceSnapshot): String? {
        if (snapshot.skippedFxValuationCount == 0 && snapshot.skippedFxCashFlowCount == 0) {
            return null
        }
        return "${snapshot.skippedFxValuationCount} valuation dates and " +
                "${snapshot.skippedFxCashFlowCount} cash flows were excluded because historical FX rates were unavailable."
    }

    companion object {
        private const val PERCENT_SCALE = 100.0
    }
}
