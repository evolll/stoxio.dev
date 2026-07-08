package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollection
import com.lamprism.stoxio.market.news.NewsIngestion
import com.lamprism.stoxio.market.news.pipeline.NewsPipeline
import com.lamprism.stoxio.market.news.pipeline.NewsPipelineRequest
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Runs the live news pipeline and stores the processed result before returning it.
 *
 * This is the single live-collection path ([NewsCollection]): every fetch, scheduled or on-demand,
 * persists what it fetched, including any article bodies pulled during the fetch, in the same call
 * via [NewsIngestion]. Storing here rather than at each caller means a body fetched once is never
 * re-fetched on the next read. Pipeline stages own collection, filtering, deduplication, final
 * limiting, content extraction and quality gating; this class stays at the persistence boundary.
 *
 * @author RollW
 */
@Service
class NewsAggregator(
    private val newsIngestion: NewsIngestion,
    private val newsPipeline: NewsPipeline,
) : NewsCollection {

    /**
     * Aggregates up to [limit] category news items across all supporting sources, stores them, and
     * returns them newest first.
     */
    override fun collectCategory(category: NewsCategory, limit: Int): List<MarketNews> {
        return collectAndStore(NewsPipelineRequest.Category(category), limit)
    }

    /**
     * Aggregates up to [limit] instrument news items across all supporting sources, stores them, and
     * returns them newest first.
     */
    override fun collectInstrument(instrumentId: String, limit: Int): List<MarketNews> {
        return collectAndStore(NewsPipelineRequest.Instrument(instrumentId), limit)
    }

    private fun collectAndStore(request: NewsPipelineRequest, limit: Int): List<MarketNews> {
        if (limit <= 0) {
            return emptyList()
        }
        return store(newsPipeline.process(request, limit))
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

    companion object {
        private val logger = LoggerFactory.getLogger(NewsAggregator::class.java)
    }
}
