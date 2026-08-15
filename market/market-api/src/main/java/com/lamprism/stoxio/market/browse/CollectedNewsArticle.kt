package com.lamprism.stoxio.market.browse

import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant

/**
 * Stored news article exposed through the admin browsing boundary.
 *
 * @author RollW
 */
data class CollectedNewsArticle(
    val id: String,
    val title: String,
    val category: NewsCategory,
    val source: String,
    val publishedAt: Instant,
)
