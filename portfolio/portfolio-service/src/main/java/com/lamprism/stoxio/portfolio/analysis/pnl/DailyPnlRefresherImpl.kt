package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service

/**
 * Recomputes native daily P/L facts from transaction history and stored daily candles.
 *
 * @author RollW
 */
@Service
class DailyPnlRefresherImpl(
    private val dailyPnlSeriesStore: DailyPnlSeriesStore,
    private val tradeRepository: TradeRepository,
    private val marketQuery: MarketQuery,
    private val tradeDateResolver: TradeDateResolver,
    private val clock: Clock,
) : DailyPnlRefresher {

    private val log = LoggerFactory.getLogger(DailyPnlRefresherImpl::class.java)

    @Async
    override fun refresh(userId: Long) {
        val trades = tradeRepository.findSettledByUserId(userId).map { it.toTrade() }
        if (trades.isEmpty()) {
            return
        }
        for ((instrumentId, instrumentTrades) in trades.groupBy { it.instrumentId }) {
            refreshInstrument(userId, instrumentId, instrumentTrades)
        }
    }

    private fun refreshInstrument(userId: Long, instrumentId: InstrumentId, trades: List<Trade>) {
        if (trades.isEmpty()) {
            return
        }
        val firstTradeDate = marketDateOf(instrumentId, trades.first())
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (firstTradeDate.isAfter(today)) {
            return
        }

        val quantityDeltaByDate = HashMap<LocalDate, BigDecimal>()
        for (trade in trades) {
            val quantity = trade.quantity ?: continue
            val signedQuantity = if (trade.side == TradeSide.SELL) {
                quantity.negate()
            } else {
                quantity
            }
            quantityDeltaByDate.merge(marketDateOf(instrumentId, trade), signedQuantity, BigDecimal::add)
        }

        val dayCount = (today.toEpochDay() - firstTradeDate.toEpochDay() + 2).toInt().coerceAtMost(MAX_CANDLE_FETCH)
        val candles = marketQuery.dailyCandles(instrumentId, dayCount)
        val candleMap = candles.associateBy { it.date }
        val tradingDates = candles.map { it.date }.sorted()
        val rows = ArrayList<DailyPnlDraft>()

        var runningQuantity = BigDecimal.ZERO
        var date = firstTradeDate
        while (!date.isAfter(today)) {
            quantityDeltaByDate[date]?.let { runningQuantity = runningQuantity.add(it) }

            val todayCandle = candleMap[date]
            if (todayCandle != null && runningQuantity.signum() != 0) {
                val close = todayCandle.close.amount
                val previousClose = previousClose(tradingDates, candleMap, date)
                val profitLoss = if (previousClose != null) {
                    close.subtract(previousClose).multiply(runningQuantity)
                } else {
                    BigDecimal.ZERO
                }
                rows.add(
                    DailyPnlDraft(
                        userId = userId,
                        instrumentId = instrumentId,
                        date = date,
                        profitLoss = profitLoss,
                        closeValue = close.multiply(runningQuantity),
                        currency = todayCandle.close.currency,
                    )
                )
            }

            date = date.plusDays(1)
        }

        dailyPnlSeriesStore.replaceFrom(userId, instrumentId, firstTradeDate, rows)
        log.info("Refreshed daily P/L for user {} instrument {} from {} to {}", userId, instrumentId, firstTradeDate, today)
    }

    private fun previousClose(
        tradingDates: List<LocalDate>,
        candleMap: Map<LocalDate, Candle>,
        date: LocalDate,
    ): BigDecimal? {
        val prior = tradingDates.lastOrNull { it.isBefore(date) } ?: return null
        return candleMap[prior]?.close?.amount
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    companion object {
        private const val MAX_CANDLE_FETCH = 2500
    }
}
