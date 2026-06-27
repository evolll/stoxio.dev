package com.lamprism.stoxio.portfolio.watchlist.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object WatchlistItemResourceKind : SystemResourceKind {
    override fun getName(): String = "WATCHLIST_ITEM"
    override fun getAliases(): List<String> = listOf()
}
