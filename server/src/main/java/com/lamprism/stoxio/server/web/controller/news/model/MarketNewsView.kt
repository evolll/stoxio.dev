package com.lamprism.stoxio.server.web.controller.news.model

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.OffsetDateTime

/**
 * Web-layer projection of a [MarketNews].
 *
 * @author RollW
 */
data class MarketNewsView(
    val id: String,
    val category: NewsCategory,
    val symbol: String?,
    val title: String,
    val summary: String,
    val content: String,
    val source: String,
    val url: String?,
    val publishedAt: OffsetDateTime,
) {
    companion object {

        @JvmStatic
        fun from(news: MarketNews): MarketNewsView = MarketNewsView(
            id = news.id,
            category = news.category,
            symbol = news.symbol,
            title = news.title,
            summary = news.summary,
            content = news.content,
            source = news.source,
            url = news.url,
            publishedAt = news.publishedAt,
        )
    }
}
