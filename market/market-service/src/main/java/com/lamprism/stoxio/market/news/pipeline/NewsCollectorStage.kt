package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.collector.NewsCollectorRegistry
import com.lamprism.stoxio.network.health.SourceFailureDetails
import com.lamprism.stoxio.network.health.SourceRequestContext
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
    private val healthMonitor: MarketSourceHealth,
) : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        if (context.candidateLimit <= 0) {
            return emptyList()
        }
        return when (val request = context.request) {
            is NewsPipelineRequest.Category -> collectCategory(request.category, context.candidateLimit)
            is NewsPipelineRequest.Instrument -> collectInstrument(request.instrumentId, context.candidateLimit)
        }
    }

    private fun collectCategory(category: NewsCategory, limit: Int): List<MarketNews> {
        return newsCollectorRegistry.collectorsFor(category).flatMap { collector ->
            collectFrom(collector, "category $category") { requestContext ->
                collector.fetchCategoryNews(category, limit, requestContext)
            }
        }
    }

    private fun collectInstrument(instrumentId: String, limit: Int): List<MarketNews> {
        val instrumentCode = instrumentCodeOf(instrumentId)
        return newsCollectorRegistry.collectorsFor(NewsCategory.STOCK).flatMap { collector ->
            collectFrom(collector, "instrument $instrumentId") { requestContext ->
                collector.fetchInstrumentNews(instrumentCode, limit, requestContext)
            }.map { item -> item.copy(instrumentId = instrumentId.trim()) }
        }
    }

    private fun instrumentCodeOf(instrumentId: String): String {
        val normalized = instrumentId.trim()
        val parsedInstrumentId = runCatching { InstrumentId.parse(normalized) }.getOrNull()
        return parsedInstrumentId?.code ?: normalized
    }

    private fun collectFrom(
        collector: NewsCollector,
        target: String,
        action: (SourceRequestContext?) -> List<MarketNews>,
    ): List<MarketNews> {
        val healthKey = NewsCollectorRegistry.healthKeyOf(collector)
        val permit = healthMonitor.tryAcquire(healthKey) ?: return emptyList()
        return runCatching { action(permit.requestContext) }
            .onSuccess { healthMonitor.recordSuccess(permit) }
            .onFailure { e ->
                val details = SourceFailureDetails.from(e)
                healthMonitor.recordFailure(permit, details.kind, details.retryAfter)
                logger.warn("News source {} failed for {}: {}", collector.sourceName, target, e.message)
            }
            .getOrDefault(emptyList())
    }

    companion object {
        private val logger = LoggerFactory.getLogger(NewsCollectorStage::class.java)
    }
}
