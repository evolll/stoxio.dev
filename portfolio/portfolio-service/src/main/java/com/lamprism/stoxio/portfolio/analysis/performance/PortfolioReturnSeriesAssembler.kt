package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.portfolio.analysis.fx.FxConversionStatus
import com.lamprism.stoxio.portfolio.analysis.fx.PortfolioFxValuator
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.CapitalCashFlow
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.RiskObservation
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioReturnSeriesAssembly.ValuationPoint
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlEntry
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlTimeline
import com.lamprism.stoxio.portfolio.event.PortfolioEventProvider
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeProvider
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import org.springframework.stereotype.Component

/**
 * Builds daily Modified Dietz returns and exact instrument contributions from persisted facts.
 *
 * @author RollW
 */
@Component
class PortfolioReturnSeriesAssembler(
    private val dailyPnlTimeline: DailyPnlTimeline,
    private val tradeProvider: TradeProvider,
    private val portfolioEventProvider: PortfolioEventProvider,
    private val tradeDateResolver: TradeDateResolver,
    private val fxValuator: PortfolioFxValuator,
) {

    fun assemble(
        userId: Long,
        displayCurrency: String,
        requestedStartDate: LocalDate,
        endDate: LocalDate,
    ): PortfolioReturnSeriesAssembly {
        val sourceStartDate = requestedStartDate.minusDays(VALUATION_SEED_DAYS)
        val valuations = assembleValuations(
            dailyPnlTimeline.entries(userId, sourceStartDate, endDate),
            displayCurrency,
        )
        val cashFlows = assembleCashFlows(userId, sourceStartDate, endDate, displayCurrency)
        val returns = modifiedDietzReturns(valuations.points, cashFlows.cashFlows, requestedStartDate)
        return PortfolioReturnSeriesAssembly(
            valuations = valuations.points,
            cashFlows = cashFlows.cashFlows,
            observations = returns.map { observation ->
                PerformanceObservation(observation.date, observation.portfolioReturn)
            },
            riskObservations = returns,
            skippedFxValuationCount = valuations.skippedFxDateCount,
            skippedFxCashFlowCount = cashFlows.skippedFxCashFlowCount,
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
            val convertedValues = linkedMapOf<String, BigDecimal>()
            var complete = true
            for ((instrumentId, value) in latestValues) {
                val converted = convert(Money.of(value.amount, value.currency), displayCurrency, date)
                if (converted == null) {
                    complete = false
                    break
                }
                convertedValues[instrumentId] = converted
            }
            if (complete) {
                points.add(ValuationPoint(date, convertedValues.values.sumOf { value -> value }, convertedValues))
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
                            instrumentId = event.instrumentId.canonical,
                            date = event.eventDate,
                            amount = converted.negate(),
                            remainingDayFraction = 0.0,
                        ),
                    )
                }
            }
        }
        return CashFlowAssembly(
            cashFlows = cashFlows.sortedWith(
                compareBy(CapitalCashFlow::date, CapitalCashFlow::instrumentId),
            ),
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
            instrumentId = trade.instrumentId.canonical,
            date = tradeDate,
            amount = amount,
            remainingDayFraction = remainingDayFraction(trade.tradedAt),
        )
    }

    private fun modifiedDietzReturns(
        points: List<ValuationPoint>,
        cashFlows: List<CapitalCashFlow>,
        requestedStartDate: LocalDate,
    ): List<RiskObservation> {
        if (points.size < 2) {
            return emptyList()
        }
        val observations = ArrayList<RiskObservation>(points.size - 1)
        var flowIndex = 0
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            while (flowIndex < cashFlows.size && !cashFlows[flowIndex].date.isAfter(previous.date)) {
                flowIndex += 1
            }
            var intervalFlowIndex = flowIndex
            val intervalFlows = mutableListOf<CapitalCashFlow>()
            while (intervalFlowIndex < cashFlows.size && !cashFlows[intervalFlowIndex].date.isAfter(current.date)) {
                intervalFlows.add(cashFlows[intervalFlowIndex])
                intervalFlowIndex += 1
            }
            flowIndex = intervalFlowIndex
            val netCashFlow = intervalFlows.sumOf(CapitalCashFlow::amount)
            val weightedCashFlow = intervalFlows.sumOf { cashFlow ->
                cashFlow.amount.multiply(BigDecimal.valueOf(weight(cashFlow, previous.date, current.date)))
            }
            val denominator = previous.value.add(weightedCashFlow)
            if (denominator.signum() <= 0) {
                continue
            }
            val numerator = current.value.subtract(previous.value).subtract(netCashFlow)
            val portfolioReturn = numerator.divide(denominator, CALCULATION_CONTEXT).toDouble()
            if (current.date.isBefore(requestedStartDate) || !isValidReturn(portfolioReturn)) {
                continue
            }
            observations.add(instrumentObservation(previous, current, intervalFlows, denominator, portfolioReturn))
        }
        return observations
    }

    private fun instrumentObservation(
        previous: ValuationPoint,
        current: ValuationPoint,
        cashFlows: List<CapitalCashFlow>,
        portfolioDenominator: BigDecimal,
        portfolioReturn: Double,
    ): RiskObservation {
        val flowsByInstrument = cashFlows.groupBy(CapitalCashFlow::instrumentId)
        val instrumentIds = previous.instrumentValues.keys + current.instrumentValues.keys + flowsByInstrument.keys
        val instrumentReturns = linkedMapOf<String, Double>()
        val contributionReturns = linkedMapOf<String, Double>()
        for (instrumentId in instrumentIds.sorted()) {
            val flows = flowsByInstrument[instrumentId].orEmpty()
            val netFlow = flows.sumOf(CapitalCashFlow::amount)
            val weightedFlow = flows.sumOf { flow ->
                flow.amount.multiply(BigDecimal.valueOf(weight(flow, previous.date, current.date)))
            }
            val instrumentDenominator = previous.instrumentValues.getOrDefault(instrumentId, BigDecimal.ZERO)
                .add(weightedFlow)
            val numerator = current.instrumentValues.getOrDefault(instrumentId, BigDecimal.ZERO)
                .subtract(previous.instrumentValues.getOrDefault(instrumentId, BigDecimal.ZERO))
                .subtract(netFlow)
            val contribution = numerator.divide(portfolioDenominator, CALCULATION_CONTEXT).toDouble()
            if (contribution.isFinite()) {
                contributionReturns[instrumentId] = contribution
            }
            if (instrumentDenominator.signum() > 0) {
                val returnValue = numerator.divide(instrumentDenominator, CALCULATION_CONTEXT).toDouble()
                if (isValidReturn(returnValue)) {
                    instrumentReturns[instrumentId] = returnValue
                }
            }
        }
        return RiskObservation(
            date = current.date,
            portfolioReturn = portfolioReturn,
            instrumentReturns = instrumentReturns,
            instrumentContributionReturns = contributionReturns,
        )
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

    private fun isValidReturn(value: Double): Boolean {
        return value.isFinite() && value >= -1.0
    }

    private data class NativeValue(
        val amount: BigDecimal,
        val currency: String,
    )

    private data class ValuationAssembly(
        val points: List<ValuationPoint>,
        val skippedFxDateCount: Int,
    )

    private data class CashFlowAssembly(
        val cashFlows: List<CapitalCashFlow>,
        val skippedFxCashFlowCount: Int,
    )

    companion object {
        private const val VALUATION_SEED_DAYS = 30L
        private const val SECONDS_PER_DAY = 86_400.0
        private val CALCULATION_CONTEXT = MathContext.DECIMAL64
    }
}
