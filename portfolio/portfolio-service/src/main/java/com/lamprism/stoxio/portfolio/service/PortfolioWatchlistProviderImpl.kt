package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.PortfolioWatchlistProvider
import com.lamprism.stoxio.portfolio.WatchlistItem
import com.lamprism.stoxio.portfolio.persistence.WatchlistItemEntity
import com.lamprism.stoxio.portfolio.persistence.WatchlistRepository
import java.time.OffsetDateTime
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
    override fun add(userId: Long, instrumentId: String): WatchlistItem {
        // Store the canonical id so a watch keyed on "STOCK_HK.00700" cannot collide with the same
        // bare code under another type, and so the stored key matches the market read API.
        val canonical = canonicalize(instrumentId)
        if (watchlistRepository.findByUserAndSymbol(userId, canonical) != null) {
            throw StoxioException(PortfolioErrorCode.ERROR_DUPLICATE_WATCH)
        }
        val entity = WatchlistItemEntity().apply {
            id = identifierGenerator.nextId()
            this.userId = userId
            this.symbol = canonical
            addedAt = OffsetDateTime.now()
        }
        return watchlistRepository.save(entity).toWatchlistItem()
    }

    @Transactional
    override fun remove(userId: Long, instrumentId: String) {
        // Look up with the same canonical key used on add so a canonical input matches an entry
        // that was stored canonically, regardless of which form the caller passes here.
        val canonical = canonicalize(instrumentId)
        // Absence is treated as already removed so remove stays idempotent for the caller.
        val entity = watchlistRepository.findByUserAndSymbol(userId, canonical) ?: return
        watchlistRepository.delete(entity)
    }

    override fun list(userId: Long): List<WatchlistItem> =
        watchlistRepository.findByUser(userId).map { it.toWatchlistItem() }

    /**
     * Normalizes an instrument id to its canonical "TYPE.code" form so the watchlist stores and
     * queries one consistent key shared with the market module.
     *
     * A canonical input (for example "STOCK_HK.00700") parses and is returned as is. A bare code
     * (for example "00700") cannot be assigned a type without a lookup, so it is kept verbatim,
     * which preserves backward compatibility with legacy rows still keyed on the bare code.
     */
    private fun canonicalize(instrumentId: String): String {
        return runCatching {
            InstrumentId.parse(instrumentId).canonical
        }.getOrDefault(instrumentId)
    }
}
