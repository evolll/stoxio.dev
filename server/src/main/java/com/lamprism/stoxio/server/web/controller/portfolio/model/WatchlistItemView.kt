package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.watchlist.WatchlistItem
import java.time.Instant

/**
 * Web-layer projection of a [WatchlistItem]. Carries the instrument's display [name] (and [type]) so
 * the watchlist UI need not fetch a quote just to show a name — quotes no longer carry one.
 *
 * @author RollW
 */
data class WatchlistItemView(
    val instrumentId: String,
    val name: String?,
    val type: String?,
    val addedAt: Instant,
) {
    companion object {

        @JvmStatic
        fun from(item: WatchlistItem, name: String?, type: String?): WatchlistItemView = WatchlistItemView(
            instrumentId = item.instrumentId.canonical,
            name = name,
            type = type,
            addedAt = item.addedAt,
        )
    }
}
