package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollection
import com.lamprism.stoxio.market.news.NewsIngestion
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Fans a news request out across every collector that supports the category, merges the per-source
 * results into one deduplicated list sorted newest first, and stores the result before returning it.
 *
 * This is the single live-collection path ([NewsCollection]): every fetch — scheduled or on-demand —
 * persists what it fetched, including any article bodies pulled during the fetch, in the same call
 * via [NewsIngestion]. Storing here rather than at each caller means a body fetched once is never
 * re-fetched on the next read. Deduplication is by URL (the same identity used for persistence);
 * articles without a URL are excluded since they cannot be persisted.
 *
 * @author RollW
 */
@Service
class NewsAggregator(
    private val newsCollectorRegistry: NewsCollectorRegistry,
    private val newsIngestion: NewsIngestion,
) : NewsCollection {

    /**
     * Aggregates up to [limit] category news items across all supporting sources, stores them, and
     * returns them newest first.
     */
    override fun collectCategory(category: NewsCategory, limit: Int): List<MarketNews> {
        val collected = newsCollectorRegistry.collectorsFor(category).flatMap { collector ->
            runCatching { collector.fetchCategoryNews(category, limit) }
                .onFailure { e ->
                    logger.warn(
                        "News source {} failed for {}: {}",
                        collector.sourceName,
                        category,
                        e.message
                    )
                }
                .getOrDefault(emptyList())
        }
        return store(mergeAndSort(collected).take(limit))
    }

    /**
     * Aggregates up to [limit] per-symbol news items across all supporting sources, stores them, and
     * returns them newest first.
     */
    override fun collectStock(symbol: String, limit: Int): List<MarketNews> {
        val collected = newsCollectorRegistry.collectorsFor(NewsCategory.STOCK).flatMap { collector ->
            runCatching { collector.fetchStockNews(symbol, limit) }
                .onFailure { e ->
                    logger.warn(
                        "News source {} failed for symbol {}: {}",
                        collector.sourceName,
                        symbol,
                        e.message
                    )
                }
                .getOrDefault(emptyList())
        }
        return store(mergeAndSort(collected).take(limit))
    }

    /**
     * Persists the freshly collected [items] through the idempotent ingestion path, then returns them
     * unchanged so the caller still gets exactly what was collected. A storage failure is swallowed so
     * a transient persistence hiccup never fails the collection the caller asked for.
     */
    private fun store(items: List<MarketNews>): List<MarketNews> {
        if (items.isNotEmpty()) {
            runCatching { newsIngestion.ingest(items) }
                .onFailure { e -> logger.warn("News ingestion failed for {} items: {}", items.size, e.message) }
        }
        return items
    }

    private fun mergeAndSort(items: List<MarketNews>): List<MarketNews> {
        val byUrl = LinkedHashMap<String, MarketNews>()
        for (item in items) {
            val url = item.url
            if (url.isNullOrBlank()) {
                continue
            }
            val existing = byUrl[url]
            byUrl[url] = if (existing == null || item.publishedAt.isBefore(existing.publishedAt)) {
                item.copy(symbol = item.symbol ?: existing?.symbol)
            } else {
                existing.copy(symbol = existing.symbol ?: item.symbol)
            }
        }
        return byUrl.values.sortedByDescending { it.publishedAt }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(NewsAggregator::class.java)
    }
}
