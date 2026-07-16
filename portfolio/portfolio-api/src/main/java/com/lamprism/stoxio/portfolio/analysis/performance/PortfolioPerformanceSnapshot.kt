package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioCorrelation
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskContributor
import java.time.LocalDate

/**
 * Portfolio return, risk, and data-quality result for one display currency and window.
 *
 * @author RollW
 */
data class PortfolioPerformanceSnapshot(
    val displayCurrency: String,
    val window: PortfolioPerformanceWindow,
    val dataDate: LocalDate? = null,
    val status: PortfolioPerformanceStatus,
    val returnMethod: PortfolioReturnMethod = PortfolioReturnMethod.MODIFIED_DIETZ_DAILY,
    val performance: PerformanceSnapshot = PerformanceSnapshot(),
    val moneyWeightedReturn: MoneyWeightedReturn = MoneyWeightedReturn(),
    val valuationCount: Int = 0,
    val cashFlowCount: Int = 0,
    val skippedFxValuationCount: Int = 0,
    val skippedFxCashFlowCount: Int = 0,
    val valuationSeries: List<PortfolioValuationPoint> = emptyList(),
    val riskContributors: List<PortfolioRiskContributor> = emptyList(),
    val correlations: List<PortfolioCorrelation> = emptyList(),
)
