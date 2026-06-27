package com.lamprism.stoxio.portfolio.watchlist

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.watchlist.PortfolioWatchlistProvider
import com.lamprism.stoxio.portfolio.watchlist.WatchlistItem
import com.lamprism.stoxio.portfolio.watchlist.persistence.WatchlistItemEntity
import com.lamprism.stoxio.portfolio.watchlist.persistence.WatchlistRepository
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default watchlist backed by the watchlist_item table. Rejects duplicates up front so the caller
 * gets a clear conflict instead of a database constraint violation.
 *
 * @author RollW
 */
@Service
class PortfolioWatchlistProviderImpl(
    private val watchlistRepository: WatchlistRepository,
    private val identifierGenerator: IdentifierGenerator,
) : PortfolioWatchlistProvider {

    @Transactional
    override fun add(userId: Long, instrumentId: InstrumentId): WatchlistItem {
        if (watchlistRepository.findByUserAndInstrument(userId, instrumentId) != null) {
            throw StoxioException(PortfolioErrorCode.ERROR_DUPLICATE_WATCH)
        }
        val entity = WatchlistItemEntity().apply {
            this.id = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            addedAt = Instant.now()
        }
        return watchlistRepository.save(entity).toWatchlistItem()
    }

    @Transactional
    override fun remove(userId: Long, instrumentId: InstrumentId) {
        // Absence is treated as already removed so remove stays idempotent for the caller.
        val entity = watchlistRepository.findByUserAndInstrument(userId, instrumentId) ?: return
        watchlistRepository.delete(entity)
    }

    override fun list(userId: Long): List<WatchlistItem> =
        watchlistRepository.findByUser(userId).map { it.toWatchlistItem() }
}
