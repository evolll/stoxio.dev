package com.lamprism.stoxio.portfolio.holding.projection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.projection.PortfolioInstrumentCursor
import com.lamprism.stoxio.user.UserDataRevision
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

/**
 * Keeps materialized holding lots current before source mutations and reads.
 *
 * @author RollW
 */
@Service
class HoldingLotProjectionGate(
    private val holdingLotRefresher: HoldingLotRefresher,
    private val portfolioInstrumentCursor: PortfolioInstrumentCursor,
    private val userDataRevision: UserDataRevision,
    private val eventPublisher: ApplicationEventPublisher,
    private val transactionTemplate: TransactionTemplate,
) {

    fun ensureCurrent(userId: Long, instrumentId: InstrumentId): Instant =
        holdingLotRefresher.refresh(userId, instrumentId)

    fun ensureCurrentForUser(userId: Long): Instant {
        repeat(MAX_READ_RETRIES) {
            val sourceVersion = userDataRevision.currentVersion(userId)
            val instrumentIds = portfolioInstrumentCursor.forUser(userId)
            while (instrumentIds.hasNext()) {
                holdingLotRefresher.refresh(userId, instrumentIds.next())
            }
            if (userDataRevision.currentVersion(userId) == sourceVersion) {
                return sourceVersion
            }
        }
        throw HoldingLotProjectionStaleException(userId)
    }

    fun <T : Any> readCurrent(
        userId: Long,
        instrumentId: InstrumentId,
        read: () -> T,
    ): T {
        repeat(MAX_READ_RETRIES) {
            val sourceVersion = ensureCurrent(userId, instrumentId)
            val result = readIfCurrent(userId, sourceVersion, read)
            if (result != null) {
                return result
            }
        }
        throw HoldingLotProjectionStaleException(userId, instrumentId)
    }

    fun <T : Any> readCurrentForUser(userId: Long, read: () -> T): T {
        repeat(MAX_READ_RETRIES) {
            val sourceVersion = ensureCurrentForUser(userId)
            val result = readIfCurrent(userId, sourceVersion, read)
            if (result != null) {
                return result
            }
        }
        throw HoldingLotProjectionStaleException(userId)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun lockForMutation(userId: Long, instrumentId: InstrumentId, expectedVersion: Instant) {
        if (!userDataRevision.lockIfCurrent(userId, expectedVersion)) {
            throw HoldingLotProjectionStaleException(userId, instrumentId)
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    fun markSourceChanged(userId: Long, instrumentId: InstrumentId) {
        userDataRevision.advanceLocked(userId)
        holdingLotRefresher.invalidate(userId, instrumentId)
        eventPublisher.publishEvent(HoldingLotRefreshRequestedEvent(userId, instrumentId))
    }

    private fun <T : Any> readIfCurrent(userId: Long, sourceVersion: Instant, read: () -> T): T? {
        return transactionTemplate.execute {
            if (!userDataRevision.lockIfCurrent(userId, sourceVersion)) {
                return@execute null
            }
            read()
        }
    }

    companion object {
        private const val MAX_READ_RETRIES = 3
    }
}
