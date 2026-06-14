package com.lamprism.stoxio.market.news.schedule

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollection
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Periodically refreshes stored news for the configured category set.
 *
 * Collection goes through [NewsCollection], which fetches from every supporting source and stores
 * what it fetched in the same call. Scheduled and on-demand collection therefore share one
 * fetch-and-store path, so this scheduler only has to drive the cadence and category set.
 *
 * @author RollW
 */
@Service
class NewsCollectScheduler(
    private val newsCollection: NewsCollection,
    private val configProvider: ConfigProvider,
    private val newsConfigKeys: NewsConfigKeys,
) {

    private val logger = LoggerFactory.getLogger(NewsCollectScheduler::class.java)

    @Scheduled(cron = "\${market.news.collect.cron:0 */30 * * * ?}")
    @Transactional
    fun collect() {
        val configured = configProvider[newsConfigKeys.categories, NewsConfigKeys.DEFAULT_CATEGORIES]
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = configured,
            label = { name -> "news category $name" },
        ) { name ->
            val category = resolve(name)
            if (category != null) {
                newsCollection.collectCategory(category, DEFAULT_LIMIT)
            }
        }
    }

    private fun resolve(name: String): NewsCategory? =
        runCatching { NewsCategory.valueOf(name.trim().uppercase()) }
            .getOrElse {
                logger.warn("Ignoring unknown news category {}", name)
                null
            }

    companion object {
        private const val DEFAULT_LIMIT = 20
    }
}
