package com.lamprism.stoxio.market.news.ingest

import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.persistence.MarketNewsEntity
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsSymbolRepository
import com.lamprism.stoxio.market.news.pipeline.NewsArticleRanker
import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Default retention policy for persisted news.
 *
 * @author RollW
 */
@Component
class NewsRetentionImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val marketNewsSymbolRepository: MarketNewsSymbolRepository,
    private val articleRanker: NewsArticleRanker,
) : NewsRetention {

    @Transactional
    override fun prune(): Int {
        val now = Instant.now()
        val candidates = marketNewsRepository.oldestPublishedBefore(
            now.minus(LOW_VALUE_RETENTION),
            PRUNE_BATCH_SIZE,
        )
        val removable = candidates.filter { article -> shouldPrune(article, now) }
        if (removable.isEmpty()) {
            return 0
        }
        val resourceIds = removable.map { it.resourceId }
        marketNewsSymbolRepository.deleteByNewsResourceIds(resourceIds)
        marketNewsRepository.deleteAll(removable)
        return removable.size
    }

    private fun shouldPrune(article: MarketNewsEntity, now: Instant): Boolean {
        val age = Duration.between(article.publishedAt, now)
        if (isLongLived(article.category)) {
            return age > LONG_LIVED_RETENTION
        }
        if (articleRanker.score(article.toMarketNews()) < LOW_QUALITY_SCORE) {
            return true
        }
        return age > STANDARD_RETENTION
    }

    private fun isLongLived(category: NewsCategory): Boolean {
        return category == NewsCategory.ANNOUNCEMENT ||
                category == NewsCategory.RESEARCH ||
                category == NewsCategory.POLICY
    }

    companion object {
        private const val PRUNE_BATCH_SIZE = 200
        private const val LOW_QUALITY_SCORE = 70
        private val LOW_VALUE_RETENTION: Duration = Duration.ofDays(30)
        private val STANDARD_RETENTION: Duration = Duration.ofDays(180)
        private val LONG_LIVED_RETENTION: Duration = Duration.ofDays(365)
    }
}
