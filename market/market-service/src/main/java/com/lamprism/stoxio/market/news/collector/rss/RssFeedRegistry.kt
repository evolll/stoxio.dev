package com.lamprism.stoxio.market.news.collector.rss

import com.lamprism.stoxio.market.news.NewsCategory

/**
 * Static registry of the RSS feeds the platform pulls, each tagged with the publisher name and the
 * news category it serves.
 *
 * @author RollW
 */
object RssFeedRegistry {

    /**
     * One configured RSS feed.
     *
     * @param publisher the outlet name, folded into the stored source as "rss/<publisher>"
     * @param category the news category this feed serves
     * @param url the feed URL
     */
    data class Feed(
        val publisher: String,
        val category: NewsCategory,
        val url: String,
    )

    val FEEDS: List<Feed> = listOf(
        Feed("cnbc", NewsCategory.GENERAL, "https://www.cnbc.com/id/100003114/device/rss/rss.html"),
        Feed("cnbc", NewsCategory.MARKET, "https://www.cnbc.com/id/15839135/device/rss/rss.html"),
        Feed("cnbc", NewsCategory.MARKET, "https://www.cnbc.com/id/20910258/device/rss/rss.html"),
        Feed("marketwatch", NewsCategory.GENERAL, "https://feeds.content.dowjones.io/public/rss/mw_topstories"),
        Feed("nasdaq", NewsCategory.MARKET, "https://www.nasdaq.com/feed/rssoutbound?category=Markets"),
    )

    /**
     * The set of categories at least one feed serves.
     */
    val SUPPORTED_CATEGORIES: Set<NewsCategory> = FEEDS.map {
        it.category
    }.toSet()

    /**
     * Returns every feed serving [category].
     */
    fun feedsFor(category: NewsCategory): List<Feed> = FEEDS.filter {
        it.category == category
    }
}
