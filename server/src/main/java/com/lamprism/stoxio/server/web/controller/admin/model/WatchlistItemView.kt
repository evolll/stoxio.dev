package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.portfolio.watchlist.WatchlistItem
import java.time.Instant

/**
 * Admin projection of one watchlist entry.
 *
 * @author RollW
 */
data class WatchlistItemView(
    val instrumentId: String,
    val addedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(item: WatchlistItem): WatchlistItemView = WatchlistItemView(
            instrumentId = item.instrumentId.toString(),
            addedAt = item.addedAt,
        )
    }
}
