package com.lamprism.stoxio.portfolio.watchlist

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant

/**
 * One instrument a user is tracking on their watchlist.
 *
 * @param userId the owning user
 * @param instrumentId the instrument being watched, in canonical TYPE.REGION.code form
 * @param addedAt when the user added this instrument to the watchlist
 *
 * @author RollW
 */
data class WatchlistItem(
    val userId: Long,
    val instrumentId: InstrumentId,
    val addedAt: Instant,
)
