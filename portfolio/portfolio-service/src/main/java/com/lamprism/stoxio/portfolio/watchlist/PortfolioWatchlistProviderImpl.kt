package com.lamprism.stoxio.portfolio.watchlist

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import com.lamprism.stoxio.portfolio.watchlist.persistence.WatchlistItemEntity
import com.lamprism.stoxio.portfolio.watchlist.persistence.WatchlistRepository
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default watchlist backed by the watchlist_item table.
 *
 * @author RollW
 */
@Service
class PortfolioWatchlistProviderImpl(
    private val watchlistRepository: WatchlistRepository,
    private val instrumentWatchlist: InstrumentWatchlist,
) : PortfolioWatchlistProvider {

    @Transactional
    override fun add(userId: Long, instrumentId: InstrumentId): WatchlistItem {
        val existing = watchlistRepository.findByUserAndInstrument(userId, instrumentId)
        if (existing != null) {
            ensureCollected(instrumentId)
            return existing.toWatchlistItem()
        }
        val entity = WatchlistItemEntity().apply {
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            addedAt = Instant.now()
        }
        val saved = watchlistRepository.save(entity).toWatchlistItem()
        ensureCollected(instrumentId)
        return saved
    }

    @Transactional
    override fun remove(userId: Long, instrumentId: InstrumentId) {
        // Absence is treated as already removed so remove stays idempotent for the caller.
        val entity = watchlistRepository.findByUserAndInstrument(userId, instrumentId) ?: return
        watchlistRepository.delete(entity)
    }

    override fun list(userId: Long): List<WatchlistItem> =
        watchlistRepository.findByUser(userId).map { it.toWatchlistItem() }

    private fun ensureCollected(instrumentId: InstrumentId) {
        instrumentWatchlist.markWatched(instrumentId, instrumentId.code)
    }
}
