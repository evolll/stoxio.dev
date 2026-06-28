package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Applies the final caller-visible limit after candidate cleanup and deduplication.
 *
 * @author RollW
 */
@Component
@Order(30)
class NewsLimitStage : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        if (context.limit <= 0) {
            return emptyList()
        }
        return items.sortedByDescending { it.publishedAt }.take(context.limit)
    }
}
