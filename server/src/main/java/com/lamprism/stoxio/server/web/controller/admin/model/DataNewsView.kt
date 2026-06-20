package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity
import java.time.Instant

data class DataNewsView(
    val title: String,
    val category: String,
    val source: String,
    val publishedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(entity: MarketNewsEntity): DataNewsView = DataNewsView(
            title = entity.title,
            category = entity.category.name,
            source = entity.source,
            publishedAt = entity.publishedAt,
        )
    }
}
