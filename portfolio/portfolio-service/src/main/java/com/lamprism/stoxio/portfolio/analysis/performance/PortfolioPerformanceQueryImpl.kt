package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.performance.PerformanceAnalysisInput
import com.lamprism.stoxio.market.performance.PerformanceAnalytics
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.market.performance.RiskFreeRateStatus
import com.lamprism.stoxio.portfolio.analysis.fx.FxConversionStatus
import com.lamprism.stoxio.portfolio.analysis.fx.PortfolioFxValuator
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlEntry
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlTimeline
import com.lamprism.stoxio.portfolio.event.PortfolioEventProvider
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeProvider
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import org.springframework.stereotype.Service

/**
 * Builds daily Modified Dietz returns and XIRR from persisted valuations and source cash flows.
 *
 * @author RollW
 */
@Service
class PortfolioPerformanceQueryImpl(
    private val dailyPnlTimeline: DailyPnlTimeline,
    private val tradeProvider: TradeProvider,
    private val portfolioEventProvider: PortfolioEventProvider,
    private val tradeDateResolver: TradeDateResolver,
    private val fxValuator: PortfolioFxValuator,
    private val performanceAnalytics: PerformanceAnalytics,
    private val clock: Clock,
) : PortfolioPerformanceQuery {

    private val xirrCalculator = XirrCalculator()

    override fun analyze(
        userId: Long,
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
    ): PortfolioPerformanceSnapshot {
        val targetCurrency = displayCurrency.uppercase()
        val endDate = LocalDate.now(clock)
        val requestedStartDate = endDate.minusDays(window.lookbackCalendarDays)
        val sourceStartDate = requestedStartDate.minusDays(VALUATION_SEED_DAYS)
        val valuationAssembly = assembleValuations(
            dailyPnlTimeline.entries(userId, sourceStartDate, endDate),
            targetCurrency,
        )
        if (valuationAssembly.points.isEmpty()) {
            return unavailable(targetCurrency, window, PortfolioPerformanceStatus.NO_VALUATION, valuationAssembly)
        }
        val cashFlowAssembly = assembleCashFlows(
            userId,
            sourceStartDate,
            endDate,
            targetCurrency,
        )
        val observations = modifiedDietzReturns(
            valuationAssembly.points,
            cashFlowAssembly.cashFlows,
            requestedStartDate,
        ).takeLast(window.targetObservationCount)
        val performance = performanceAnalytics.analyze(
            PerformanceAnalysisInput(
                returns = observations,
                riskFreeRateStatus = RiskFreeRateStatus.ASSUMED_ZERO,
            ),
        )
        val moneyWeightedReturn = moneyWeightedReturn(
            valuationAssembly.points,
            cashFlowAssembly,
            requestedStartDate,
        )
        val status = when {
            observations.size < window.minimumObservationCount -> PortfolioPerformanceStatus.INSUFFICIENT_HISTORY
            valuationAssembly.skippedFxDateCount > 0 || cashFlowAssembly.skippedFxCashFlowCount > 0 ->
                PortfolioPerformanceStatus.FX_INCOMPLETE

            else -> PortfolioPerformanceStatus.AVAILABLE
        }
        return PortfolioPerformanceSnapshot(
            displayCurrency = targetCurrency,
            window = window,
            dataDate = valuationAssembly.points.last().date,
            status = status,
            performance = performance,
            moneyWeightedReturn = moneyWeightedReturn,
            valuationCount = valuationAssembly.points.size,
            cashFlowCount = cashFlowAssembly.cashFlows.size,
            skippedFxValuationCount = valuationAssembly.skippedFxDateCount,
            skippedFxCashFlowCount = cashFlowAssembly.skippedFxCashFlowCount,
        )
    }

    private fun assembleValuations(
        entries: List<DailyPnlEntry>,
        displayCurrency: String,
    ): ValuationAssembly {
        val latestValues = linkedMapOf<String, NativeValue>()
        val points = ArrayList<ValuationPoint>()
        var skippedFxDateCount = 0
        for ((date, dailyEntries) in entries.groupBy(DailyPnlEntry::date).toSortedMap()) {
            dailyEntries.forEach { entry ->
                latestValues[entry.instrumentId] = NativeValue(entry.closeValue, entry.currency)
            }
            var total = BigDecimal.ZERO
            var complete = true
            for (value in latestValues.values) {
                val projection = fxValuator.historical(Money.of(value.amount, value.currency), displayCurrency, date)
                if (!isComplete(projection.status)) {
                    complete = false
                    break
                }
                total = total.add(projection.target.amount)
            }
            if (complete) {
                points.add(ValuationPoint(date, total))
            } else {
                skippedFxDateCount += 1
            }
        }
        return ValuationAssembly(points, skippedFxDateCount)
    }

    private fun assembleCashFlows(
        userId: Long,
        startDate: LocalDate,
        endDate: LocalDate,
        displayCurrency: String,
    ): CashFlowAssembly {
        val cashFlows = ArrayList<CapitalCashFlow>()
        var skippedFxCashFlowCount = 0
        val trades = tradeProvider.list(
            userId = userId,
            instrumentId = null,
            side = null,
            status = TradeStatus.SETTLED,
            startTime = null,
            endTime = null,
            limit = null,
        )
        for (trade in trades) {
            val tradeDate = tradeDateResolver.resolve(trade.instrumentId, trade.tradedAt)
            if (tradeDate.isBefore(startDate) || tradeDate.isAfter(endDate)) {
                continue
            }
            val cashFlow = tradeCashFlow(trade, tradeDate, displayCurrency)
            if (cashFlow == null) {
                skippedFxCashFlowCount += 1
            } else {
                cashFlows.add(cashFlow)
            }
        }
        for (event in portfolioEventProvider.list(userId)) {
            if (event.eventDate.isBefore(startDate) || event.eventDate.isAfter(endDate)) {
                continue
            }
            for (cash in event.payload.cashAdjustments()) {
                val converted = convert(cash, displayCurrency, event.eventDate)
                if (converted == null) {
                    skippedFxCashFlowCount += 1
                } else {
                    cashFlows.add(
                        CapitalCashFlow(
                            date = event.eventDate,
                            amount = converted.negate(),
                            remainingDayFraction = 0.0,
                        ),
                    )
                }
            }
        }
        return CashFlowAssembly(
            cashFlows = cashFlows.sortedBy(CapitalCashFlow::date),
            skippedFxCashFlowCount = skippedFxCashFlowCount,
        )
    }

    private fun tradeCashFlow(
        trade: Trade,
        tradeDate: LocalDate,
        displayCurrency: String,
    ): CapitalCashFlow? {
        val quantity = trade.quantity ?: return null
        val price = trade.price ?: return null
        val principal = convert(price.times(quantity), displayCurrency, tradeDate) ?: return null
        var fees = BigDecimal.ZERO
        for (line in trade.feeDetail?.lines.orEmpty()) {
            val convertedFee = convert(line.amount, displayCurrency, tradeDate) ?: return null
            fees = fees.add(convertedFee)
        }
        val amount = when (trade.side) {
            TradeSide.BUY -> principal.add(fees)
            TradeSide.SELL -> principal.subtract(fees).negate()
        }
        if (trade.side == TradeSide.SELL && amount.signum() >= 0) {
            return null
        }
        return CapitalCashFlow(
            date = tradeDate,
            amount = amount,
            remainingDayFraction = remainingDayFraction(trade.tradedAt),
        )
    }

    private fun modifiedDietzReturns(
        points: List<ValuationPoint>,
        cashFlows: List<CapitalCashFlow>,
        requestedStartDate: LocalDate,
    ): List<PerformanceObservation> {
        if (points.size < 2) {
            return emptyList()
        }
        val observations = ArrayList<PerformanceObservation>(points.size - 1)
        var flowIndex = 0
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            while (flowIndex < cashFlows.size && !cashFlows[flowIndex].date.isAfter(previous.date)) {
                flowIndex += 1
            }
            var intervalFlowIndex = flowIndex
            var netCashFlow = BigDecimal.ZERO
            var weightedCashFlow = BigDecimal.ZERO
            while (intervalFlowIndex < cashFlows.size && !cashFlows[intervalFlowIndex].date.isAfter(current.date)) {
                val cashFlow = cashFlows[intervalFlowIndex]
                netCashFlow = netCashFlow.add(cashFlow.amount)
                weightedCashFlow = weightedCashFlow.add(
                    cashFlow.amount.multiply(BigDecimal.valueOf(weight(cashFlow, previous.date, current.date))),
                )
                intervalFlowIndex += 1
            }
            flowIndex = intervalFlowIndex
            val denominator = previous.value.add(weightedCashFlow)
            if (denominator.signum() <= 0) {
                continue
            }
            val returnValue = current.value
                .subtract(previous.value)
                .subtract(netCashFlow)
                .divide(denominator, CALCULATION_CONTEXT)
                .toDouble()
            if (current.date.isBefore(requestedStartDate) || !returnValue.isFinite() || returnValue < -1.0) {
                continue
            }
            observations.add(PerformanceObservation(current.date, returnValue))
        }
        return observations
    }

    private fun moneyWeightedReturn(
        points: List<ValuationPoint>,
        cashFlowAssembly: CashFlowAssembly,
        requestedStartDate: LocalDate,
    ): MoneyWeightedReturn {
        if (cashFlowAssembly.skippedFxCashFlowCount > 0) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INCOMPLETE_CASH_FLOWS)
        }
        val opening = points.lastOrNull { point -> !point.date.isAfter(requestedStartDate) }
            ?: points.firstOrNull { point -> !point.date.isBefore(requestedStartDate) }
            ?: return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        val closing = points.last()
        if (!closing.date.isAfter(opening.date)) {
            return MoneyWeightedReturn(status = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS)
        }
        val xirrCashFlows = ArrayList<DatedCashFlow>()
        if (opening.value.signum() > 0) {
            xirrCashFlows.add(DatedCashFlow(opening.date, opening.value.negate().toDouble()))
        }
        cashFlowAssembly.cashFlows
            .asSequence()
            .filter { cashFlow -> cashFlow.date.isAfter(opening.date) && !cashFlow.date.isAfter(closing.date) }
            .mapTo(xirrCashFlows) { cashFlow -> DatedCashFlow(cashFlow.date, cashFlow.amount.negate().toDouble()) }
        if (closing.value.signum() > 0) {
            xirrCashFlows.add(DatedCashFlow(closing.date, closing.value.toDouble()))
        }
        return xirrCalculator.calculate(xirrCashFlows)
    }

    private fun weight(
        cashFlow: CapitalCashFlow,
        previousDate: LocalDate,
        currentDate: LocalDate,
    ): Double {
        val periodDays = ChronoUnit.DAYS.between(previousDate, currentDate).coerceAtLeast(1)
        val remainingWholeDays = ChronoUnit.DAYS.between(cashFlow.date, currentDate).coerceAtLeast(0)
        return ((remainingWholeDays + cashFlow.remainingDayFraction) / periodDays.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun remainingDayFraction(tradedAt: OffsetDateTime): Double {
        val elapsedSeconds = tradedAt.toLocalTime().toSecondOfDay().toDouble()
        return ((SECONDS_PER_DAY - elapsedSeconds) / SECONDS_PER_DAY).coerceIn(0.0, 1.0)
    }

    private fun convert(money: Money, displayCurrency: String, date: LocalDate): BigDecimal? {
        val projection = fxValuator.historical(money, displayCurrency, date)
        return projection.target.amount.takeIf { isComplete(projection.status) }
    }

    private fun isComplete(status: FxConversionStatus): Boolean {
        return status == FxConversionStatus.CONVERTED || status == FxConversionStatus.SAME_CURRENCY
    }

    private fun unavailable(
        displayCurrency: String,
        window: PortfolioPerformanceWindow,
        status: PortfolioPerformanceStatus,
        valuationAssembly: ValuationAssembly,
    ): PortfolioPerformanceSnapshot = PortfolioPerformanceSnapshot(
        displayCurrency = displayCurrency,
        window = window,
        status = status,
        valuationCount = valuationAssembly.points.size,
        skippedFxValuationCount = valuationAssembly.skippedFxDateCount,
    )

    private data class NativeValue(
        val amount: BigDecimal,
        val currency: String,
    )

    private data class ValuationPoint(
        val date: LocalDate,
        val value: BigDecimal,
    )

    private data class ValuationAssembly(
        val points: List<ValuationPoint>,
        val skippedFxDateCount: Int,
    )

    private data class CapitalCashFlow(
        val date: LocalDate,
        val amount: BigDecimal,
        val remainingDayFraction: Double,
    )

    private data class CashFlowAssembly(
        val cashFlows: List<CapitalCashFlow>,
        val skippedFxCashFlowCount: Int,
    )

    companion object {
        private const val VALUATION_SEED_DAYS = 30L
        private const val SECONDS_PER_DAY = 86_400.0
        private val CALCULATION_CONTEXT = java.math.MathContext.DECIMAL64
    }
}
