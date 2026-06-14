package com.lamprism.stoxio.portfolio

import java.time.OffsetDateTime

/**
 * One instrument a user is tracking on their watchlist.
 *
 * @param userId the owning user
 * @param instrumentId the instrument identifier being watched, normally the canonical "TYPE.code" form
 *        (for example "STOCK_HK.00700"); legacy rows may still hold a bare upstream code
 * @param addedAt when the user added this instrument to the watchlist
 *
 * @author RollW
 */
data class WatchlistItem(
    val userId: Long,
    val instrumentId: String,
    val addedAt: OffsetDateTime,
)
