package com.lamprism.stoxio.portfolio.watchlist.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to the watchlist_item table, including the lookups that back add, remove and list.
 *
 * @author RollW
 */
@Repository
class WatchlistRepository(
    watchlistItemDao: WatchlistItemDao,
) : CommonRepository<WatchlistItemEntity, String>(watchlistItemDao) {

    /**
     * Returns every watchlist entry owned by [userId].
     */
    fun findByUser(userId: Long): List<WatchlistItemEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(WatchlistItemEntity_.userId), userId) },
            Sort.by(Sort.Direction.DESC, WatchlistItemEntity_.ADDED_AT),
        )

    /**
     * Returns the entry for [userId] and [instrumentId], or null if the instrument is not watched.
     */
    fun findByUserAndInstrument(userId: Long, instrumentId: InstrumentId): WatchlistItemEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(WatchlistItemEntity_.userId), userId),
                cb.equal(root.get(WatchlistItemEntity_.instrumentId), instrumentId.canonical),
            )
        }.orElse(null)
}
