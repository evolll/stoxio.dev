package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Evaluates quantity invariants from paged source streams without materializing the full timeline.
 *
 * @author RollW
 */
@Component
class PortfolioQuantityTimeline(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val tradeDateResolver: TradeDateResolver,
) {

    fun quantityOn(
        userId: Long,
        instrumentId: InstrumentId,
        date: LocalDate,
        excludedSourceInstrumentEventId: String? = null,
    ): BigDecimal {
        var quantity = BigDecimal.ZERO
        val trades = CursorIterator<Trade> { cursor ->
            settledTradeQuery.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        while (trades.hasNext()) {
            val trade = trades.next()
            if (tradeDateOf(instrumentId, trade).isAfter(date)) {
                break
            }
            quantity = quantity.add(signedQuantity(trade))
        }
        val events = CursorIterator<PortfolioEvent> { cursor ->
            portfolioEventLog.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        while (events.hasNext()) {
            val event = events.next()
            if (event.eventDate.isAfter(date)) {
                break
            }
            if (excludedSourceInstrumentEventId != null && event.sourceInstrumentEventId == excludedSourceInstrumentEventId) {
                continue
            }
            quantity = quantity.add(event.payload.quantityChange())
        }
        return quantity
    }

    fun remainsNonNegative(
        userId: Long,
        instrumentId: InstrumentId,
        newEventDate: LocalDate,
        newQuantityDelta: BigDecimal,
    ): Boolean {
        val trades = CursorIterator<Trade> { cursor ->
            settledTradeQuery.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        val events = CursorIterator<PortfolioEvent> { cursor ->
            portfolioEventLog.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        var nextTrade = trades.nextOrNull()?.let { trade -> DatedTrade(tradeDateOf(instrumentId, trade), trade) }
        var nextEvent = events.nextOrNull()
        var newEventPending = true
        var quantity = BigDecimal.ZERO
        while (nextTrade != null || nextEvent != null || newEventPending) {
            val date = nextDate(nextTrade, nextEvent, newEventDate.takeIf { newEventPending })
            while (true) {
                val event = nextEvent ?: break
                if (event.eventDate != date) {
                    break
                }
                quantity = quantity.add(event.payload.quantityChange())
                if (quantity.signum() < 0) {
                    return false
                }
                nextEvent = events.nextOrNull()
            }
            if (newEventPending && newEventDate == date) {
                quantity = quantity.add(newQuantityDelta)
                if (quantity.signum() < 0) {
                    return false
                }
                newEventPending = false
            }
            while (true) {
                val datedTrade = nextTrade ?: break
                if (datedTrade.date != date) {
                    break
                }
                quantity = quantity.add(signedQuantity(datedTrade.trade))
                if (quantity.signum() < 0) {
                    return false
                }
                nextTrade = trades.nextOrNull()?.let { trade -> DatedTrade(tradeDateOf(instrumentId, trade), trade) }
            }
        }
        return true
    }

    private fun nextDate(
        nextTrade: DatedTrade?,
        nextEvent: PortfolioEvent?,
        newEventDate: LocalDate?,
    ): LocalDate {
        var earliest = newEventDate
        nextTrade?.date?.let { date ->
            if (earliest == null || date.isBefore(earliest)) {
                earliest = date
            }
        }
        nextEvent?.eventDate?.let { date ->
            if (earliest == null || date.isBefore(earliest)) {
                earliest = date
            }
        }
        return earliest ?: error("Quantity timeline has no remaining action.")
    }

    private fun signedQuantity(trade: Trade): BigDecimal {
        val quantity = trade.quantity ?: return BigDecimal.ZERO
        if (trade.side == TradeSide.SELL) {
            return quantity.negate()
        }
        return quantity
    }

    private fun tradeDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private fun <T> Iterator<T>.nextOrNull(): T? {
        if (!hasNext()) {
            return null
        }
        return next()
    }

    private class DatedTrade(
        val date: LocalDate,
        val trade: Trade,
    )

    private class CursorIterator<T>(
        private val batchLoader: (T?) -> List<T>,
    ) : Iterator<T> {
        private var currentBatch: List<T> = emptyList()
        private var currentIndex = 0
        private var cursor: T? = null
        private var exhausted = false

        override fun hasNext(): Boolean {
            while (currentIndex >= currentBatch.size && !exhausted) {
                currentBatch = batchLoader(cursor)
                currentIndex = 0
                if (currentBatch.size < SOURCE_BATCH_SIZE) {
                    exhausted = true
                }
                cursor = currentBatch.lastOrNull()
            }
            return currentIndex < currentBatch.size
        }

        override fun next(): T {
            if (!hasNext()) {
                throw NoSuchElementException()
            }
            return currentBatch[currentIndex++]
        }
    }

    companion object {
        private const val SOURCE_BATCH_SIZE = 100
    }
}
