package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.transaction.TransactionRecord
import com.lamprism.stoxio.portfolio.transaction.TransactionType
import com.lamprism.stoxio.portfolio.transaction.TransactionLedger
import java.math.BigDecimal
import java.time.LocalDate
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
    private val transactionLedger: TransactionLedger,
    private val marketQuery: MarketQuery,
) : DailyPnlRefresher {

    private val log = LoggerFactory.getLogger(DailyPnlRefresherImpl::class.java)

    @Async
    override fun refresh(userId: Long) {
        val records = transactionLedger.recordsOf(userId)
        if (records.isEmpty()) {
            return
        }
        for ((instrumentId, instrumentRecords) in records.groupBy { it.instrumentId }) {
            refreshInstrument(userId, instrumentId, instrumentRecords)
        }
    }

    private fun refreshInstrument(userId: Long, instrumentId: InstrumentId, records: List<TransactionRecord>) {
        if (records.isEmpty()) {
            return
        }
        val firstTradeDate = records.first().txDate
        val today = LocalDate.now()
        if (firstTradeDate.isAfter(today)) {
            return
        }

        val quantityDeltaByDate = HashMap<LocalDate, BigDecimal>()
        for (record in records) {
            val signedQuantity = if (record.type == TransactionType.SELL) {
                record.quantity.negate()
            } else {
                record.quantity
            }
            quantityDeltaByDate.merge(record.txDate, signedQuantity, BigDecimal::add)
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

    companion object {
        private const val MAX_CANDLE_FETCH = 2500
    }
}
