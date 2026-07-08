package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.market.news.NewsCategory

/**
 * Gates on-demand news refreshes for first-page reads.
 *
 * @author RollW
 */
interface NewsRefreshGate {

    fun canRefreshStock(symbol: String): Boolean

    fun canRefreshCategory(category: NewsCategory): Boolean

    fun recordStockRefresh(symbol: String, collectedItemCount: Int)

    fun recordCategoryRefresh(category: NewsCategory, collectedItemCount: Int)
}
