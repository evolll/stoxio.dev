package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.MultiCurrencyMoney
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentRegistry
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.portfolio.analysis.fx.FxConversionStatus
import com.lamprism.stoxio.portfolio.analysis.fx.FxProjection
import com.lamprism.stoxio.portfolio.analysis.fx.PortfolioFxValuator
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlTimeline
import com.lamprism.stoxio.portfolio.holding.HoldingBook
import com.lamprism.stoxio.portfolio.holding.HoldingSnapshot
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Default portfolio analyzer. Joins stored holdings with market quotes, preserves native monetary
 * facts during aggregation, then projects the result into the requested display currency.
 *
 * Multi-currency aggregation keeps unlike currencies separate until a target currency is requested.
 *
 * @author RollW
 */
@Service
class PortfolioAnalyzerImpl(
    private val holdingBook: HoldingBook,
    private val dailyPnlTimeline: DailyPnlTimeline,
    private val marketQuery: MarketQuery,
    private val instrumentRegistry: InstrumentRegistry,
    private val fxValuator: PortfolioFxValuator,
) : PortfolioAnalyzer {

    override fun positions(userId: Long, displayCurrency: String): List<PortfolioPosition> {
        val target = displayCurrency.uppercase()
        return holdingBook.activeSnapshots(userId)
            .groupBy { it.instrumentId }
            .mapNotNull { (canonical, snapshots) -> positionOf(canonical, snapshots, target) }
    }

    override fun position(userId: Long, instrumentId: InstrumentId, displayCurrency: String): PortfolioPosition? {
        val snapshots = holdingBook.activeSnapshots(userId, instrumentId)
        if (snapshots.isEmpty()) {
            return null
        }
        return positionOf(instrumentId.canonical, snapshots, displayCurrency.uppercase())
    }

    private fun positionOf(canonical: String, snapshots: List<HoldingSnapshot>, target: String): PortfolioPosition? {
        val id = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: return null
        val quantity = snapshots.sumOf { it.quantity }
        if (quantity.signum() == 0) {
            return null
        }
        val quote = marketQuery.latestQuote(id)
        val nativeCurrency = quote?.last?.currency?.uppercase() ?: snapshots.first().currency.uppercase()
        val cost = weightedCost(snapshots, quantity)
        if (quote == null) {
            return PortfolioPosition(
                instrumentId = id,
                name = instrumentName(id, canonical),
                quantity = quantity,
                costPrice = Money.of(cost, nativeCurrency),
                lastPrice = Money.of(BigDecimal.ZERO, nativeCurrency),
                marketValue = Money.of(BigDecimal.ZERO, target),
                today = ProfitLoss(Money.of(BigDecimal.ZERO, target), 0.0),
                total = ProfitLoss(Money.of(BigDecimal.ZERO, target), 0.0),
                pricingStatus = PortfolioPositionPricingStatus.QUOTE_UNAVAILABLE,
            )
        }

        val metrics = positionMetrics(quantity, cost, quote.last.amount, quote.changePercent)
        val convertedValue = currentProjection(metrics.nativeMarketValue, nativeCurrency, target)
        val convertedTotalPl = currentProjection(metrics.nativeTotalProfitLoss, nativeCurrency, target)
        val convertedTodayPl = currentProjection(metrics.nativeTodayProfitLoss, nativeCurrency, target)
        if (hasMissingRate(convertedValue, convertedTotalPl, convertedTodayPl)) {
            return PortfolioPosition(
                instrumentId = id,
                name = instrumentName(id, canonical),
                quantity = quantity,
                costPrice = Money.of(cost, nativeCurrency),
                lastPrice = quote.last,
                marketValue = Money.of(BigDecimal.ZERO, target),
                today = ProfitLoss(Money.of(BigDecimal.ZERO, target), metrics.changePercent),
                total = ProfitLoss(Money.of(BigDecimal.ZERO, target), metrics.totalPercent),
                pricingStatus = PortfolioPositionPricingStatus.FX_UNAVAILABLE,
            )
        }
        return PortfolioPosition(
            instrumentId = id,
            name = instrumentName(id, canonical),
            quantity = quantity,
            costPrice = Money.of(cost, quote.last.currency),
            lastPrice = quote.last,
            marketValue = convertedValue.target,
            today = ProfitLoss(convertedTodayPl.target, metrics.changePercent),
            total = ProfitLoss(convertedTotalPl.target, metrics.totalPercent),
            pricingStatus = PortfolioPositionPricingStatus.PRICED,
        )
    }

    private fun weightedCost(snapshots: List<HoldingSnapshot>, quantity: BigDecimal): BigDecimal {
        val numerator = snapshots.fold(BigDecimal.ZERO) { acc, snapshot ->
            acc.add(snapshot.quantity.multiply(snapshot.costPrice))
        }
        return numerator.divide(quantity, CALC_SCALE, RoundingMode.HALF_UP)
    }

    private fun positionMetrics(
        quantity: BigDecimal,
        cost: BigDecimal,
        lastPrice: BigDecimal,
        changePercent: Double,
    ): PositionMetrics {
        val nativeMarketValue = quantity.multiply(lastPrice)
        val nativeTotalProfitLoss = lastPrice.subtract(cost).multiply(quantity)
        val totalPercent = percentChange(lastPrice.subtract(cost), cost)
        val todayFactor = BigDecimal.valueOf(changePercent)
            .divide(
                BigDecimal.valueOf(100.0).add(BigDecimal.valueOf(changePercent)),
                CALC_SCALE,
                RoundingMode.HALF_UP
            )
        val nativeTodayProfitLoss = nativeMarketValue.multiply(todayFactor)
        return PositionMetrics(
            nativeMarketValue = nativeMarketValue,
            nativeTotalProfitLoss = nativeTotalProfitLoss,
            nativeTodayProfitLoss = nativeTodayProfitLoss,
            totalPercent = totalPercent,
            changePercent = changePercent,
        )
    }

    private fun percentChange(change: BigDecimal, base: BigDecimal): Double {
        if (base.compareTo(BigDecimal.ZERO) == 0) {
            return 0.0
        }
        return change.divide(base, CALC_SCALE, RoundingMode.HALF_UP)
            .multiply(PERCENT_SCALE)
            .toDouble()
    }

    private fun hasMissingRate(vararg projections: FxProjection): Boolean {
        return projections.any { it.status == FxConversionStatus.MISSING_RATE }
    }

    private fun instrumentName(id: InstrumentId, fallback: String): String {
        return instrumentRegistry.register(id)?.name ?: fallback
    }

    override fun summary(userId: Long, displayCurrency: String): PortfolioSummary {
        val target = displayCurrency.uppercase()
        val all = positions(userId, target)
        val priced = all.filter { it.pricingStatus == PortfolioPositionPricingStatus.PRICED }
        val totalValue = priced.sumOf { it.marketValue.amount }
        val totalPl = priced.sumOf { it.total.profitLoss.amount }
        val todayPl = priced.sumOf { it.today.profitLoss.amount }
        val totalCost = totalValue.subtract(totalPl)

        val totalPercent = if (totalCost.compareTo(BigDecimal.ZERO) == 0) {
            0.0
        } else {
            totalPl.divide(totalCost, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(PERCENT_SCALE)
                .toDouble()
        }

        // Today percent = today P/L / (market value - today P/L), i.e. vs yesterday's value
        val yesterdayValue = totalValue.subtract(todayPl)
        val todayPercent = if (yesterdayValue.compareTo(BigDecimal.ZERO) == 0) {
            0.0
        } else {
            todayPl.divide(yesterdayValue, CALC_SCALE, RoundingMode.HALF_UP)
                .multiply(PERCENT_SCALE)
                .toDouble()
        }

        return PortfolioSummary(
            totalValue = Money.of(totalValue, target),
            today = ProfitLoss(
                profitLoss = Money.of(todayPl, target),
                percent = todayPercent,
            ),
            total = ProfitLoss(
                profitLoss = Money.of(totalPl, target),
                percent = totalPercent,
            ),
        )
    }

    private class DailyPortfolioAmounts(
        val profitLoss: MultiCurrencyMoney = MultiCurrencyMoney.zero(),
        val closeValue: MultiCurrencyMoney = MultiCurrencyMoney.zero(),
    ) {
        fun plus(profitLoss: Money, closeValue: Money): DailyPortfolioAmounts {
            return DailyPortfolioAmounts(
                profitLoss = this.profitLoss.plus(profitLoss),
                closeValue = this.closeValue.plus(closeValue),
            )
        }
    }

    private data class PositionMetrics(
        val nativeMarketValue: BigDecimal,
        val nativeTotalProfitLoss: BigDecimal,
        val nativeTodayProfitLoss: BigDecimal,
        val totalPercent: Double,
        val changePercent: Double,
    )

    override fun calendar(
        userId: Long,
        displayCurrency: String,
        start: LocalDate,
        end: LocalDate
    ): List<PortfolioCalendarEntry> {
        val target = displayCurrency.uppercase()
        val stored = dailyPnlTimeline.entries(userId, start, end)

        val byDate = mutableMapOf<LocalDate, DailyPortfolioAmounts>()
        for (e in stored) {
            val profitLoss = Money.of(e.profitLoss, e.currency)
            val closeValue = Money.of(e.closeValue, e.currency)
            val amounts = byDate.getOrPut(e.date) { DailyPortfolioAmounts() }
            byDate[e.date] = amounts.plus(profitLoss, closeValue)
        }

        return byDate.entries.sortedBy { it.key }.map { (date, amounts) ->
            val projectedProfitLoss = fxValuator.historical(amounts.profitLoss, target, date)
            val projectedCloseValue = fxValuator.historical(amounts.closeValue, target, date)
            val baseValue = projectedCloseValue.target.amount.subtract(projectedProfitLoss.target.amount)
            val percent = if (baseValue.compareTo(BigDecimal.ZERO) != 0) {
                projectedProfitLoss.target.amount.divide(baseValue, CALC_SCALE, RoundingMode.HALF_UP)
                    .multiply(PERCENT_SCALE)
                    .toDouble()
            } else {
                0.0
            }
            PortfolioCalendarEntry(date, projectedProfitLoss.target, percent)
        }
    }

    private fun currentProjection(amount: BigDecimal, from: String, to: String): FxProjection {
        return fxValuator.current(Money.of(amount, from), to)
    }

    companion object {
        private val PERCENT_SCALE: BigDecimal = BigDecimal.valueOf(100)
        private const val CALC_SCALE = 10
    }
}
