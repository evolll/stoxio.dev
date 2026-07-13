package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import org.springframework.stereotype.Service

/**
 * Streams the union of a user's trade and portfolio-event instruments in canonical order.
 *
 * @author RollW
 */
@Service
class PortfolioInstrumentCursorImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
) : PortfolioInstrumentCursor {

    override fun forUser(userId: Long): Iterator<InstrumentId> = UserInstrumentIterator(userId)

    private inner class UserInstrumentIterator(
        private val userId: Long,
    ) : Iterator<InstrumentId> {
        private var afterInstrumentId: String? = null
        private var currentBatch: List<InstrumentId> = emptyList()
        private var currentIndex = 0
        private var exhausted = false

        override fun hasNext(): Boolean {
            while (currentIndex >= currentBatch.size && !exhausted) {
                currentBatch = nextBatch(userId, afterInstrumentId)
                currentIndex = 0
                if (currentBatch.isEmpty()) {
                    exhausted = true
                } else {
                    afterInstrumentId = currentBatch.last().canonical
                }
            }
            return currentIndex < currentBatch.size
        }

        override fun next(): InstrumentId {
            if (!hasNext()) {
                throw NoSuchElementException()
            }
            return currentBatch[currentIndex++]
        }
    }

    private fun nextBatch(userId: Long, afterInstrumentId: String?): List<InstrumentId> {
        val tradeIds = settledTradeQuery.instrumentIdsByUserAfter(userId, afterInstrumentId, BATCH_SIZE)
        val eventIds = portfolioEventLog.instrumentIdsByUserAfter(userId, afterInstrumentId, BATCH_SIZE)
        return merge(tradeIds, eventIds)
    }

    private fun merge(tradeIds: List<InstrumentId>, eventIds: List<InstrumentId>): List<InstrumentId> {
        val merged = ArrayList<InstrumentId>(BATCH_SIZE)
        var tradeIndex = 0
        var eventIndex = 0
        while (merged.size < BATCH_SIZE && (tradeIndex < tradeIds.size || eventIndex < eventIds.size)) {
            val tradeId = tradeIds.getOrNull(tradeIndex)
            val eventId = eventIds.getOrNull(eventIndex)
            when {
                tradeId == null -> {
                    merged.add(requireNotNull(eventId))
                    eventIndex++
                }
                eventId == null -> {
                    merged.add(tradeId)
                    tradeIndex++
                }
                tradeId.canonical < eventId.canonical -> {
                    merged.add(tradeId)
                    tradeIndex++
                }
                eventId.canonical < tradeId.canonical -> {
                    merged.add(eventId)
                    eventIndex++
                }
                else -> {
                    merged.add(tradeId)
                    tradeIndex++
                    eventIndex++
                }
            }
        }
        return merged
    }

    companion object {
        private const val BATCH_SIZE = 100
    }
}
