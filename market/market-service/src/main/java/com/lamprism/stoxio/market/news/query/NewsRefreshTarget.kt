package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.market.news.NewsCategory

/**
 * Identifies the read target whose on-demand refresh is being gated.
 *
 * @author RollW
 */
sealed interface NewsRefreshTarget {

    data class Instrument(val instrumentId: String) : NewsRefreshTarget

    data class Category(val category: NewsCategory) : NewsRefreshTarget
}
