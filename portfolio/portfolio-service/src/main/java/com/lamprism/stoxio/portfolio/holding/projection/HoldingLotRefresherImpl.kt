package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.user.UserDataRevision
import java.time.Instant
import java.util.LinkedHashMap
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * Rebuilds open lots by replaying settled facts in market-date order.
 *
 * @author RollW
 */
@Service
class HoldingLotRefresherImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val holdingLotRepository: HoldingLotRepository,
    private val holdingLotRecalculation: HoldingLotRecalculation,
    private val userDataRevision: UserDataRevision,
    private val transactionTemplate: TransactionTemplate,
) : HoldingLotRefresher {

    private val cacheMonitor = Any()
    private val refreshedVersions = LinkedHashMap<HoldingLotProjectionTarget, Instant>(
        INITIAL_CACHE_CAPACITY,
        CACHE_LOAD_FACTOR,
        true,
    )

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    override fun refresh(userId: Long, instrumentId: InstrumentId): Instant {
        val target = HoldingLotProjectionTarget(userId, instrumentId)
        val currentVersion = userDataRevision.currentVersion(userId)
        if (isRefreshed(target, currentVersion)) {
            return currentVersion
        }
        repeat(MAX_RECALCULATION_ATTEMPTS) {
            val sourceVersion = userDataRevision.currentVersion(userId)
            val lots = holdingLotRecalculation.calculate(
                userId = userId,
                instrumentId = instrumentId,
                trades = CursorIterator<Trade> { cursor ->
                    settledTradeQuery.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
                },
                events = CursorIterator<PortfolioEvent> { cursor ->
                    portfolioEventLog.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
                },
            )
            val replaced = transactionTemplate.execute {
                if (!userDataRevision.lockIfCurrent(userId, sourceVersion)) {
                    return@execute false
                }
                holdingLotRepository.replace(
                    userId,
                    instrumentId,
                    lots.asSequence().map { lot -> lot.toEntity() },
                )
                true
            } ?: false
            if (replaced) {
                remember(target, sourceVersion)
                return sourceVersion
            }
        }
        throw HoldingLotProjectionStaleException(userId, instrumentId)
    }

    override fun invalidate(userId: Long, instrumentId: InstrumentId) {
        synchronized(cacheMonitor) {
            refreshedVersions.remove(HoldingLotProjectionTarget(userId, instrumentId))
        }
    }

    private fun isRefreshed(target: HoldingLotProjectionTarget, version: Instant): Boolean {
        return synchronized(cacheMonitor) {
            refreshedVersions[target] == version
        }
    }

    private fun remember(target: HoldingLotProjectionTarget, version: Instant) {
        synchronized(cacheMonitor) {
            refreshedVersions[target] = version
            while (refreshedVersions.size > MAX_CACHED_TARGETS) {
                val iterator = refreshedVersions.entries.iterator()
                if (!iterator.hasNext()) {
                    return
                }
                iterator.next()
                iterator.remove()
            }
        }
    }

    private fun HoldingLot.toEntity(): HoldingLotEntity = HoldingLotEntity().apply {
        userId = this@toEntity.userId
        instrumentId = this@toEntity.instrumentId.canonical
        acquiredDate = this@toEntity.acquiredDate
        quantity = this@toEntity.quantity
        costPrice = this@toEntity.costPrice
        currency = this@toEntity.currency
    }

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
        private const val MAX_RECALCULATION_ATTEMPTS = 3
        private const val INITIAL_CACHE_CAPACITY = 256
        private const val CACHE_LOAD_FACTOR = 0.75f
        private const val MAX_CACHED_TARGETS = 10_000
    }
}
