package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.performance.PerformanceAnalysisInput
import com.lamprism.stoxio.market.performance.PerformanceAnalytics
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.market.performance.RiskFreeRateProvider
import com.lamprism.stoxio.market.performance.RiskFreeRateTenor
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.CapitalCashFlow
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.ValuationPoint
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskCalculator
import java.time.Clock
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Calculates portfolio performance from the shared cash-flow-correct return series.
 *
 * @author RollW
 */
@Service
class PortfolioPerformanceQueryImpl(
    private val returnSeriesAssembler: PortfolioReturnSeriesAssembler,
    private val performanceAnalytics: PerformanceAnalytics,
    private val riskFreeRateProvider: RiskFreeRateProvider,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val clock: Clock,
) : PortfolioPerformanceQuery {

    private val logger = LoggerFactory.getLogger(PortfolioPerformanceQueryImpl::class.java)
    private val xirrCalculator = XirrCalculator()
    private val riskCalculator = PortfolioRiskCalculator()

    override fun analyze(
        userId: Long,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
    ): PortfolioPerformanceSnapshot {
        val targetCurrency = displayCurrency.uppercase()
        val endDate = LocalDate.now(clock)
        val requestedStartDate = endDate.minusDays(window.lookbackCalendarDays)
        runCatching { dailyPnlRefresher.ensureCurrent(userId) }
            .onFailure { cause ->
                logger.warn(
                    "Failed to refresh daily P/L before performance query for user {}",
                    userId,
                    cause
                )
            }
        val assembly = returnSeriesAssembler.assemble(userId, targetCurrency, requestedStartDate, endDate)
        if (assembly.valuations.isEmpty()) {
            return unavailable(targetCurrency, window, PortfolioPerformanceStatus.NO_VALUATION, assembly)
        }
        val observations = assembly.observations.takeLast(window.targetObservationCount)
        val riskFreeRate = riskFreeRateProvider.dailyReturns(
            currency = targetCurrency,
            tenor = riskFreeRateTenor(window),
            observationDates = observations.map(PerformanceObservation::date),
            annualizationFactor = ANNUALIZATION_FACTOR,
        )
        val performance = performanceAnalytics.analyze(
            PerformanceAnalysisInput(
                returns = observations,
                riskFreeReturns = riskFreeRate.observations,
                riskFreeRateStatus = riskFreeRate.status,
            ),
        )
        val riskObservations = assembly.riskObservations.takeLast(window.targetObservationCount)
        val moneyWeightedReturn = moneyWeightedReturn(
            assembly.valuations,
            assembly.cashFlows,
            assembly.skippedFxCashFlowCount,
            requestedStartDate,
        )
        val status = when {
            observations.size < window.minimumObservationCount -> PortfolioPerformanceStatus.INSUFFICIENT_HISTORY
            assembly.skippedFxValuationCount > 0 || assembly.skippedFxCashFlowCount > 0 ->
                PortfolioPerformanceStatus.FX_INCOMPLETE

            else -> PortfolioPerformanceStatus.AVAILABLE
        }
        return PortfolioPerformanceSnapshot(
            displayCurrency = targetCurrency,
            window = window,
            dataDate = assembly.valuations.last().date,
            status = status,
            performance = performance,
            moneyWeightedReturn = moneyWeightedReturn,
            valuationCount = assembly.valuations.size,
            cashFlowCount = assembly.cashFlows.size,
            skippedFxValuationCount = assembly.skippedFxValuationCount,
            skippedFxCashFlowCount = assembly.skippedFxCashFlowCount,
            valuationSeries = valuationSeries(assembly.valuations, targetCurrency, window),
            riskContributors = riskCalculator.contributors(
                riskObservations,
                assembly.valuations.lastOrNull(),
                performance.drawdown,
            ),
            correlations = riskCalculator.correlations(riskObservations, assembly.valuations.lastOrNull()),
        )
    }

    private fun moneyWeightedReturn(
        valuations: List<ValuationPoint>,
        cashFlows: List<CapitalCashFlow>,
        skippedFxCashFlowCount: Int,
        requestedStartDate: LocalDate,
    ): MoneyWeightedReturn {
        if (skippedFxCashFlowCount > 0) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INCOMPLETE_CASH_FLOWS)
        }
        val opening = valuations.lastOrNull { point -> !point.date.isAfter(requestedStartDate) }
            ?: valuations.firstOrNull { point -> !point.date.isBefore(requestedStartDate) }
            ?: return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        val closing = valuations.last()
        if (!closing.date.isAfter(opening.date)) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        }
        val xirrCashFlows = ArrayList<DatedCashFlow>()
        if (opening.value.signum() > 0) {
            xirrCashFlows.add(DatedCashFlow(opening.date, opening.value.negate().toDouble()))
        }
        cashFlows.asSequence()
            .filter { cashFlow -> cashFlow.date.isAfter(opening.date) && !cashFlow.date.isAfter(closing.date) }
            .mapTo(xirrCashFlows) { cashFlow -> DatedCashFlow(cashFlow.date, cashFlow.amount.negate().toDouble()) }
        if (closing.value.signum() > 0) {
            xirrCashFlows.add(DatedCashFlow(closing.date, closing.value.toDouble()))
        }
        return xirrCalculator.calculate(xirrCashFlows)
    }

    private fun riskFreeRateTenor(window: PortfolioPerformanceWindow): RiskFreeRateTenor = when (window) {
        PortfolioPerformanceWindow.ONE_YEAR -> RiskFreeRateTenor.ONE_YEAR
        PortfolioPerformanceWindow.THREE_YEARS,
        PortfolioPerformanceWindow.ALL -> RiskFreeRateTenor.THREE_YEARS
    }

    private fun valuationSeries(
        valuations: List<ValuationPoint>,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
    ): List<PortfolioValuationPoint> {
        val maximumPoints = if (window.targetObservationCount == Int.MAX_VALUE) {
            valuations.size
        } else {
            (window.targetObservationCount + 1).coerceAtMost(valuations.size)
        }
        return valuations.takeLast(maximumPoints).map { valuation ->
            PortfolioValuationPoint(
                date = valuation.date,
                totalValue = Money.of(valuation.value, displayCurrency),
            )
        }
    }

    private fun unavailable(
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
        status: PortfolioPerformanceStatus,
        assembly: PortfolioReturnSeriesAssembly,
    ): PortfolioPerformanceSnapshot = PortfolioPerformanceSnapshot(
        displayCurrency = displayCurrency,
        window = window,
        status = status,
        valuationCount = assembly.valuations.size,
        skippedFxValuationCount = assembly.skippedFxValuationCount,
        skippedFxCashFlowCount = assembly.skippedFxCashFlowCount,
        valuationSeries = valuationSeries(assembly.valuations, displayCurrency, window),
    )

    companion object {
        private const val ANNUALIZATION_FACTOR = 252
    }
}
