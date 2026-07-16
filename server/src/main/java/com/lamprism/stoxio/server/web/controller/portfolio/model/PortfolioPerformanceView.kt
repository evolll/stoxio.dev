package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.portfolio.analysis.performance.MoneyWeightedReturn
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceSnapshot
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceStatus
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnMethod
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioCorrelation
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskContributor
import java.time.LocalDate

/**
 * Web projection of portfolio return, risk, and calculation completeness.
 *
 * @author RollW
 */
data class PortfolioPerformanceView(
    val displayCurrency: String,
    val window: PortfolioPerformanceWindow,
    val dataDate: LocalDate?,
    val status: PortfolioPerformanceStatus,
    val returnMethod: PortfolioReturnMethod,
    val performance: PerformanceSnapshot,
    val moneyWeightedReturn: MoneyWeightedReturn,
    val valuationCount: Int,
    val cashFlowCount: Int,
    val skippedFxValuationCount: Int,
    val skippedFxCashFlowCount: Int,
    val valuationSeries: List<PortfolioValuationPointView>,
    val riskContributors: List<PortfolioRiskContributor>,
    val correlations: List<PortfolioCorrelation>,
) {
    companion object {
        @JvmStatic
        fun from(snapshot: PortfolioPerformanceSnapshot): PortfolioPerformanceView = PortfolioPerformanceView(
            displayCurrency = snapshot.displayCurrency,
            window = snapshot.window,
            dataDate = snapshot.dataDate,
            status = snapshot.status,
            returnMethod = snapshot.returnMethod,
            performance = snapshot.performance,
            moneyWeightedReturn = snapshot.moneyWeightedReturn,
            valuationCount = snapshot.valuationCount,
            cashFlowCount = snapshot.cashFlowCount,
            skippedFxValuationCount = snapshot.skippedFxValuationCount,
            skippedFxCashFlowCount = snapshot.skippedFxCashFlowCount,
            valuationSeries = snapshot.valuationSeries.map(PortfolioValuationPointView::from),
            riskContributors = snapshot.riskContributors,
            correlations = snapshot.correlations,
        )
    }
}
