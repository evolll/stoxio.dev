package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.PortfolioCalendarEntry
import com.lamprism.stoxio.portfolio.PortfolioPosition
import com.lamprism.stoxio.portfolio.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.PortfolioSummary
import com.lamprism.stoxio.portfolio.ProfitLoss
import com.lamprism.stoxio.portfolio.persistence.DailyPnlRepository
import com.lamprism.stoxio.portfolio.persistence.HoldingRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Default portfolio analyzer. Joins each stored holding with its latest quote to derive market value
 * and profit or loss in the holding's native currency, converts those to the requested display
 * currency, then rolls the converted positions up into totals.
 *
 * Converting before summing fixes the cross-currency error of adding raw values across markets (for
 * example CNY and USD). When no rate to the display currency is available the position stays in its
 * native currency.
 *
 * @author RollW
 */
@Service
class PortfolioAnalyzerImpl(
    private val holdingRepository: HoldingRepository,
    private val dailyPnlRepository: DailyPnlRepository,
    private val marketQuery: MarketQuery,
    private val exchangeRateProvider: ExchangeRateProvider,
) : PortfolioAnalyzer {

    override fun positions(userId: Long, displayCurrency: String): List<PortfolioPosition> {
        val target = displayCurrency.uppercase()
        // Each buy is stored as a separate lot row, so one instrument can have many rows. Group by
        // instrument and aggregate before enriching so a position renders once, with a quantity that
        // sums the lots and a cost that is their quantity-weighted average.
        return holdingRepository.findByUser(userId)
            .groupBy { it.instrumentId }
            .mapNotNull { (canonical, lots) ->
                val id = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: return@mapNotNull null
                val quote = marketQuery.latestQuote(id)

                val quantity = lots.sumOf { it.quantity }
                if (quantity.signum() == 0) {
                    return@mapNotNull null
                }
                val weightedCostNumerator = lots.fold(BigDecimal.ZERO) { acc, lot ->
                    acc.add(lot.quantity.multiply(lot.costPrice))
                }
                val cost = weightedCostNumerator.divide(quantity, CALC_SCALE, RoundingMode.HALF_UP)
                val nativeCurrency = quote?.last?.currency?.uppercase() ?: lots.first().currency.uppercase()

                if (quote == null) {
                    return@mapNotNull PortfolioPosition(
                        instrumentId = id,
                        name = marketQuery.instrumentName(id) ?: canonical,
                        quantity = quantity,
                        costPrice = Money.of(cost, nativeCurrency),
                        lastPrice = Money.of(BigDecimal.ZERO, nativeCurrency),
                        marketValue = Money.of(BigDecimal.ZERO, target),
                        today = ProfitLoss(
                            profitLoss = Money.of(BigDecimal.ZERO, target),
                            percent = 0.0,
                        ),
                        total = ProfitLoss(
                            profitLoss = Money.of(BigDecimal.ZERO, target),
                            percent = 0.0,
                        ),
                        pricingStatus = PortfolioPositionPricingStatus.QUOTE_UNAVAILABLE,
                    )
                }

                val lastPrice = quote.last.amount
                val nativeMarketValue = quantity.multiply(lastPrice)

                // Total P/L: current value vs cost basis
                val nativeTotalPl = lastPrice.subtract(cost).multiply(quantity)
                val totalPercent = if (cost.compareTo(BigDecimal.ZERO) == 0) {
                    0.0
                } else {
                    lastPrice.subtract(cost)
                        .divide(cost, CALC_SCALE, RoundingMode.HALF_UP)
                        .multiply(PERCENT_SCALE)
                        .toDouble()
                }

                // Today P/L: derived from the day's change percent applied to market value
                val changePercent = quote.changePercent
                val todayFactor = BigDecimal.valueOf(changePercent)
                    .divide(
                        BigDecimal.valueOf(100.0).add(BigDecimal.valueOf(changePercent)),
                        CALC_SCALE,
                        RoundingMode.HALF_UP
                    )
                val nativeTodayPl = nativeMarketValue.multiply(todayFactor)

                val convertedValue = convert(nativeMarketValue, nativeCurrency, target)
                val convertedTotalPl = convert(nativeTotalPl, nativeCurrency, target)
                val convertedTodayPl = convert(nativeTodayPl, nativeCurrency, target)

                PortfolioPosition(
                    instrumentId = id,
                    name = marketQuery.instrumentName(id) ?: canonical,
                    quantity = quantity,
                    costPrice = Money.of(cost, nativeCurrency),
                    lastPrice = quote.last,
                    marketValue = Money.of(convertedValue, target),
                    today = ProfitLoss(
                        profitLoss = Money.of(convertedTodayPl, target),
                        percent = changePercent,
                    ),
                    total = ProfitLoss(
                        profitLoss = Money.of(convertedTotalPl, target),
                        percent = totalPercent,
                    ),
                    pricingStatus = PortfolioPositionPricingStatus.PRICED,
                )
            }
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

    override fun calendar(
        userId: Long,
        displayCurrency: String,
        start: LocalDate,
        end: LocalDate
    ): List<PortfolioCalendarEntry> {
        val target = displayCurrency.uppercase()
        val stored = dailyPnlRepository.findByUserAndDateRange(userId, start, end)

        data class DayAgg(var pl: BigDecimal = BigDecimal.ZERO, var value: BigDecimal = BigDecimal.ZERO)

        val byDate = mutableMapOf<LocalDate, DayAgg>()
        for (e in stored) {
            val agg = byDate.getOrPut(e.date) { DayAgg() }
            agg.pl = agg.pl.add(convert(e.profitLoss, e.currency, target))
            agg.value = agg.value.add(convert(e.closeValue, e.currency, target))
        }

        return byDate.entries.sortedBy { it.key }.map { (date, agg) ->
            val baseValue = agg.value.subtract(agg.pl)
            val percent = if (baseValue.compareTo(BigDecimal.ZERO) != 0) {
                agg.pl.divide(baseValue, CALC_SCALE, RoundingMode.HALF_UP)
                    .multiply(PERCENT_SCALE)
                    .toDouble()
            } else {
                0.0
            }
            PortfolioCalendarEntry(date, Money.of(agg.pl, target), percent)
        }
    }

    private fun convert(amount: BigDecimal, from: String, to: String): BigDecimal =
        exchangeRateProvider.convert(Money.of(amount, from), to).amount

    companion object {
        private val PERCENT_SCALE: BigDecimal = BigDecimal.valueOf(100)
        private const val CALC_SCALE = 10
    }
}
