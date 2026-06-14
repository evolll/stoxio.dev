package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.WatchlistItem
import java.time.OffsetDateTime

/**
 * Web-layer projection of a [WatchlistItem].
 *
 * @author RollW
 */
data class WatchlistItemView(
    val instrumentId: String,
    val addedAt: OffsetDateTime,
) {
    companion object {

        @JvmStatic
        fun from(item: WatchlistItem): WatchlistItemView = WatchlistItemView(
            instrumentId = item.instrumentId,
            addedAt = item.addedAt,
        )
    }
}
