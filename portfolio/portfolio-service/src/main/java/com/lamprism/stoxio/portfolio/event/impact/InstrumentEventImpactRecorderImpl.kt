package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventRecorder
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioQuantityTimeline
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionStaleException
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.user.UserDataRevision
import org.springframework.stereotype.Service

/**
 * Records portfolio events caused by due instrument events.
 *
 * @author RollW
 */
@Service
class InstrumentEventImpactRecorderImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val portfolioQuantityTimeline: PortfolioQuantityTimeline,
    private val portfolioEventRecorder: PortfolioEventRecorder,
    private val userDataRevision: UserDataRevision,
) : InstrumentEventImpactRecorder {
    override fun recordImpacts(source: InstrumentEvent) {
        val tradeUsers = UserIdIterator { afterUserId ->
            settledTradeQuery.userIdsByInstrumentAfter(source.instrumentId, afterUserId, USER_BATCH_SIZE)
        }
        val impactedUsers = UserIdIterator { afterUserId ->
            portfolioEventLog.userIdsBySourceImpactAfter(source.id, afterUserId, USER_BATCH_SIZE)
        }
        var nextTradeUserId = tradeUsers.nextOrNull()
        var nextImpactedUserId = impactedUsers.nextOrNull()
        while (nextTradeUserId != null || nextImpactedUserId != null) {
            val userId = nextUserId(nextTradeUserId, nextImpactedUserId)
            if (nextTradeUserId == userId) {
                nextTradeUserId = tradeUsers.nextOrNull()
            }
            if (nextImpactedUserId == userId) {
                nextImpactedUserId = impactedUsers.nextOrNull()
            }
            recordImpactForUser(userId, source)
        }
    }

    private fun recordImpactForUser(
        userId: Long,
        source: InstrumentEvent,
    ) {
        repeat(MAX_RECONCILIATION_ATTEMPTS) {
            val sourceVersion = userDataRevision.currentVersion(userId)
            val quantity = portfolioQuantityTimeline.quantityOn(
                userId,
                source.instrumentId,
                source.eligibilityDate,
                source.id,
            )
            val impact = quantity.takeIf { it.signum() > 0 }
                ?.let { eligibleQuantity -> source.payload.portfolioImpacts(eligibleQuantity).firstOrNull() }
            try {
                portfolioEventRecorder.reconcileFromInstrumentEvent(userId, source, impact, sourceVersion)
                return
            } catch (_: HoldingLotProjectionStaleException) {
                // A source mutation committed while the eligible quantity was being calculated.
            }
        }
        throw HoldingLotProjectionStaleException(userId, source.instrumentId)
    }

    private fun nextUserId(tradeUserId: Long?, impactedUserId: Long?): Long = when {
        tradeUserId == null -> requireNotNull(impactedUserId)
        impactedUserId == null -> tradeUserId
        else -> minOf(tradeUserId, impactedUserId)
    }

    private fun <T> Iterator<T>.nextOrNull(): T? {
        if (!hasNext()) {
            return null
        }
        return next()
    }

    private class UserIdIterator(
        private val batchLoader: (Long?) -> List<Long>,
    ) : Iterator<Long> {
        private var currentBatch: List<Long> = emptyList()
        private var currentIndex = 0
        private var cursor: Long? = null
        private var exhausted = false

        override fun hasNext(): Boolean {
            while (currentIndex >= currentBatch.size && !exhausted) {
                currentBatch = batchLoader(cursor)
                currentIndex = 0
                if (currentBatch.size < USER_BATCH_SIZE) {
                    exhausted = true
                }
                cursor = currentBatch.lastOrNull()
            }
            return currentIndex < currentBatch.size
        }

        override fun next(): Long {
            if (!hasNext()) {
                throw NoSuchElementException()
            }
            return currentBatch[currentIndex++]
        }
    }

    companion object {
        private const val USER_BATCH_SIZE = 100
        private const val MAX_RECONCILIATION_ATTEMPTS = 3
    }
}
