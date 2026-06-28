package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.collector.NewsCollectorRegistry
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Starts the news pipeline by collecting bounded candidates from every supporting source.
 *
 * @author RollW
 */
@Component
@Order(10)
class NewsCollectorStage(
    private val newsCollectorRegistry: NewsCollectorRegistry,
) : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        if (context.candidateLimit <= 0) {
            return emptyList()
        }
        return when (val request = context.request) {
            is NewsPipelineRequest.Category -> collectCategory(request.category, context.candidateLimit)
            is NewsPipelineRequest.Stock -> collectStock(request.symbol, context.candidateLimit)
        }
    }

    private fun collectCategory(category: NewsCategory, limit: Int): List<MarketNews> {
        return newsCollectorRegistry.collectorsFor(category).flatMap { collector ->
            runCatching { collector.fetchCategoryNews(category, limit) }
                .onFailure { e ->
                    logger.warn("News source {} failed for {}: {}", collector.sourceName, category, e.message)
                }
                .getOrDefault(emptyList())
        }
    }

    private fun collectStock(symbol: String, limit: Int): List<MarketNews> {
        return newsCollectorRegistry.collectorsFor(NewsCategory.STOCK).flatMap { collector ->
            runCatching { collector.fetchStockNews(symbol, limit) }
                .onFailure { e ->
                    logger.warn("News source {} failed for symbol {}: {}", collector.sourceName, symbol, e.message)
                }
                .getOrDefault(emptyList())
        }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(NewsCollectorStage::class.java)
    }
}
