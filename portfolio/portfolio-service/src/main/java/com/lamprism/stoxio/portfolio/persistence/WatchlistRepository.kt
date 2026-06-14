package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the watchlist_item table, including the lookups that back add, remove and list.
 */
@Component
class WatchlistRepository(
    watchlistItemDao: WatchlistItemDao,
) : CommonRepository<WatchlistItemEntity, String>(watchlistItemDao) {

    /**
     * Returns every watchlist entry owned by [userId].
     */
    fun findByUser(userId: Long): List<WatchlistItemEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<Long>(WatchlistItemEntity_.USER_ID), userId) },
            Sort.by(Sort.Direction.DESC, WatchlistItemEntity_.ADDED_AT),
        )

    /**
     * Returns the entry for [userId] and [symbol], or null if the symbol is not watched.
     */
    fun findByUserAndSymbol(userId: Long, symbol: String): WatchlistItemEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get<Long>(WatchlistItemEntity_.USER_ID), userId),
                cb.equal(root.get<String>(WatchlistItemEntity_.SYMBOL), symbol),
            )
        }.orElse(null)
}
