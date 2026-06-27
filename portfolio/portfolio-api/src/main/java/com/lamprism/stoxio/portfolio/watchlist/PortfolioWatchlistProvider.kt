package com.lamprism.stoxio.portfolio.watchlist

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode

/**
 * Manages a user's watchlist: the set of instruments they track without holding a position.
 *
 * @author RollW
 */
interface PortfolioWatchlistProvider {

    /**
     * Adds [instrumentId] to [userId]'s watchlist and returns the created item.
     *
     * @throws com.lamprism.stoxio.common.StoxioException with
     * [PortfolioErrorCode.ERROR_DUPLICATE_WATCH] if the instrument is already watched
     */
    fun add(userId: Long, instrumentId: InstrumentId): WatchlistItem

    /**
     * Removes [instrumentId] from [userId]'s watchlist. A no-op if it was not watched.
     */
    fun remove(userId: Long, instrumentId: InstrumentId)

    /**
     * Returns every instrument [userId] is watching.
     */
    fun list(userId: Long): List<WatchlistItem>
}
