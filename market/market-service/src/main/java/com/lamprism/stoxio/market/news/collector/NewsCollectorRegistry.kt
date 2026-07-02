package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollector
import com.lamprism.stoxio.market.news.NewsErrorCode
import org.springframework.stereotype.Component

/**
 * Resolves the [NewsCollector] beans that serve a news category.
 *
 * Injecting every collector via Spring keeps source selection open for extension: new sources
 * register as beans and are picked up here without changing callers. Reads fan out across all
 * collectors that support the category so the aggregated result spans every source.
 *
 * @author RollW
 */
@Component
class NewsCollectorRegistry(
    private val collectors: List<NewsCollector>,
    private val healthMonitor: SourceHealthMonitor,
) {

    /**
     * Returns every registered collector that supports [category].
     *
     * @throws StoxioException with [NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE] if none supports it
     */
    fun collectorsFor(category: NewsCategory): List<NewsCollector> {
        val supporting = collectors.filter { it.supports(category) && healthMonitor.isHealthy(healthKeyOf(it)) }
        if (supporting.isEmpty()) {
            throw StoxioException(NewsErrorCode.ERROR_NEWS_SOURCE_UNAVAILABLE)
        }
        return supporting
    }

    companion object {
        fun healthKeyOf(collector: NewsCollector): String = "$HEALTH_SCOPE:${collector.sourceName}"

        private const val HEALTH_SCOPE = "news"
    }
}
