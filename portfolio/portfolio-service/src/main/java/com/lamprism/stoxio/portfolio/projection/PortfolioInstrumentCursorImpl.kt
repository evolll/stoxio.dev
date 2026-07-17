package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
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
    private val holdingLotRepository: HoldingLotRepository,
) : PortfolioInstrumentCursor {

    override fun forUser(userId: Long): Iterator<InstrumentId> = UserInstrumentIterator(userId)

    private inner class UserInstrumentIterator(
        private val userId: Long,
    ) : Iterator<InstrumentId> {
        private val holdingInstrumentIds = holdingLotRepository.findActiveInstrumentIdsByUser(userId)
        private var afterInstrumentId: String? = null
        private var currentBatch: List<InstrumentId> = emptyList()
        private var currentIndex = 0
        private var exhausted = false

        override fun hasNext(): Boolean {
            while (currentIndex >= currentBatch.size && !exhausted) {
                currentBatch = nextBatch(userId, afterInstrumentId, holdingInstrumentIds)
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

    private fun nextBatch(
        userId: Long,
        afterInstrumentId: String?,
        holdingInstrumentIds: List<InstrumentId>,
    ): List<InstrumentId> {
        val tradeIds = settledTradeQuery.instrumentIdsByUserAfter(userId, afterInstrumentId, BATCH_SIZE)
        val eventIds = portfolioEventLog.instrumentIdsByUserAfter(userId, afterInstrumentId, BATCH_SIZE)
        val holdingIds = holdingInstrumentIds.filter { instrumentId ->
            afterInstrumentId == null || instrumentId.canonical > afterInstrumentId
        }
        return merge(tradeIds, eventIds, holdingIds)
    }

    private fun merge(vararg sources: List<InstrumentId>): List<InstrumentId> {
        return sources.asSequence()
            .flatten()
            .distinctBy { instrumentId -> instrumentId.canonical }
            .sortedBy { instrumentId -> instrumentId.canonical }
            .take(BATCH_SIZE)
            .toList()
    }

    companion object {
        private const val BATCH_SIZE = 100
    }
}
