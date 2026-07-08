package com.lamprism.stoxio.market.news

import java.time.Instant

/**
 * A normalized news item independent of the upstream source it came from.
 *
 * Every collector maps its source specific payload onto this shape so the read API, REST layer and
 * agent tools see one consistent model regardless of where the news originated.
 *
 * @param id the stable identifier of this stored item
 * @param category the news category
 * @param instrumentId the canonical instrument id this item is about, or null when it is not instrument specific
 * @param title the headline
 * @param summary a short preview for quick scanning by the agent
 * @param content the full article body for detailed analysis
 * @param source the upstream source name, for example "eastmoney"
 * @param url the canonical link to the full article, or null when none is available
 * @param publishedAt when the source published the item
 *
 * @author RollW
 */
data class MarketNews(
    val id: String,
    val category: NewsCategory,
    val instrumentId: String?,
    val title: String,
    val summary: String,
    val content: String,
    val source: String,
    val url: String?,
    val publishedAt: Instant,
)
