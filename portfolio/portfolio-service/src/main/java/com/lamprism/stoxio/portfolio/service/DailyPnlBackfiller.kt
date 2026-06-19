package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.TransactionType
import com.lamprism.stoxio.portfolio.persistence.DailyPnlEntity
import com.lamprism.stoxio.portfolio.persistence.DailyPnlRepository
import com.lamprism.stoxio.portfolio.persistence.TransactionRecordEntity
import com.lamprism.stoxio.portfolio.persistence.TransactionRecordRepository
import java.math.BigDecimal
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Asynchronously rebuilds the portfolio_daily_pnl table per instrument from the transaction history.
 *
 * Daily P/L for a date is the close-to-close move multiplied by the quantity actually held on that
 * date, and the held quantity changes over time as lots are bought and sold. Driving the rebuild
 * from transaction_record (rather than from currently active lots) is what makes both facts correct:
 * the timeline of held quantity is reconstructed from signed trades, and a fully sold instrument
 * still keeps the history of the days it was held. Each row stores native-currency P/L so conversion
 * happens only at query time.
 *
 * @author RollW
 */
@Component
class DailyPnlBackfiller(
    private val dailyPnlRepository: DailyPnlRepository,
    private val transactionRepository: TransactionRecordRepository,
    private val marketQuery: MarketQuery,
) {

    private val log = LoggerFactory.getLogger(DailyPnlBackfiller::class.java)

    @Async
    fun backfill(userId: Long) {
        val txs = transactionRepository.findByUser(userId)
        if (txs.isEmpty()) {
            return
        }
        for ((canonical, canonicalTxs) in txs.groupBy { it.instrumentId }) {
            val instrumentId = runCatching { InstrumentId.parse(canonical) }.getOrNull() ?: continue
            backfillInstrument(userId, instrumentId, canonicalTxs)
        }
    }

    /**
     * Rebuilds the full daily P/L series for one instrument from its earliest trade date to today.
     *
     * A full rebuild (delete from the first trade date, then recompute) is used instead of an
     * incremental append because any new trade shifts the held quantity for every later date, so the
     * previously stored rows for those dates are stale. The cost is bounded by one daily-candle fetch
     * and a few hundred row writes per instrument.
     *
     * @param txs all transactions for [userId] and [instrumentId], oldest first
     */
    @Transactional
    fun backfillInstrument(userId: Long, instrumentId: InstrumentId, txs: List<TransactionRecordEntity>) {
        if (txs.isEmpty()) {
            return
        }
        val firstTxDate = txs.first().txDate
        val today = LocalDate.now()
        if (firstTxDate.isAfter(today)) {
            return
        }

        // A buy adds and a sell removes shares on its trade date; collapsing same-date trades into one
        // signed delta lets the day scan advance the running quantity by date.
        val deltaByDate = HashMap<LocalDate, BigDecimal>()
        for (tx in txs) {
            val signed = if (tx.txType == TransactionType.SELL) {
                tx.quantity.negate()
            } else {
                tx.quantity
            }
            deltaByDate.merge(tx.txDate, signed, BigDecimal::add)
        }

        val dayCount = (today.toEpochDay() - firstTxDate.toEpochDay() + 2).toInt().coerceAtMost(MAX_CANDLE_FETCH)
        val candles = marketQuery.dailyCandles(instrumentId, dayCount)
        val candleMap = candles.associateBy { it.date }
        val tradingDates = candles.map { it.date }.sorted()

        dailyPnlRepository.deleteByUserAndInstrumentFrom(userId, instrumentId, firstTxDate)

        var runningQuantity = BigDecimal.ZERO
        var date = firstTxDate
        while (!date.isAfter(today)) {
            // Apply the day's trades before valuing it, so a same-day buy is counted as held by close.
            deltaByDate[date]?.let { runningQuantity = runningQuantity.add(it) }

            val todayCandle = candleMap[date]
            if (todayCandle != null && runningQuantity.signum() != 0) {
                val close = todayCandle.close.amount
                val prevClose = previousClose(tradingDates, candleMap, date)
                val profitLoss = if (prevClose != null) {
                    close.subtract(prevClose).multiply(runningQuantity)
                } else {
                    BigDecimal.ZERO
                }
                val closeValue = close.multiply(runningQuantity)

                val entity = DailyPnlEntity()
                entity.userId = userId
                entity.instrumentId = instrumentId.canonical
                entity.date = date
                entity.profitLoss = profitLoss
                entity.closeValue = closeValue
                entity.currency = todayCandle.close.currency
                dailyPnlRepository.save(entity)
            }

            date = date.plusDays(1)
        }

        log.info("Backfilled daily P/L for user {} instrument {} from {} to {}", userId, instrumentId, firstTxDate, today)
    }

    /**
     * Returns the close of the nearest trading day strictly before [date], or null when none exists
     * in the fetched window. Walking back to the previous trading day (not the previous calendar day)
     * avoids a zero P/L on the session after every weekend or holiday gap.
     */
    private fun previousClose(
        tradingDates: List<LocalDate>,
        candleMap: Map<LocalDate, Candle>,
        date: LocalDate,
    ): BigDecimal? {
        val prior = tradingDates.lastOrNull { it.isBefore(date) } ?: return null
        return candleMap[prior]?.close?.amount
    }

    companion object {
        private const val MAX_CANDLE_FETCH = 2500
    }
}
