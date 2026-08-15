package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.browse.CollectedNewsArticle
import java.time.Instant

data class DataNewsView(
    val id: String,
    val title: String,
    val category: String,
    val source: String,
    val publishedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(article: CollectedNewsArticle): DataNewsView = DataNewsView(
            id = article.id,
            title = article.title,
            category = article.category.name,
            source = article.source,
            publishedAt = article.publishedAt,
        )
    }
}
