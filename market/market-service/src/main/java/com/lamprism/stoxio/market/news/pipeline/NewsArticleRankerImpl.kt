package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import org.springframework.stereotype.Component

/**
 * Default usefulness ranking for collected news articles.
 *
 * @author RollW
 */
@Component
class NewsArticleRankerImpl(
    private val sourceReputation: NewsSourceReputation,
) : NewsArticleRanker {

    override fun best(items: List<MarketNews>, limit: Int): List<MarketNews> {
        if (limit <= 0) {
            return emptyList()
        }
        return items.sortedWith(articleComparator()).take(limit)
    }

    override fun newestFirst(items: List<MarketNews>): List<MarketNews> {
        return items.sortedByDescending { it.publishedAt }
    }

    private fun articleComparator(): Comparator<MarketNews> {
        return compareByDescending<MarketNews> { score(it) }
            .thenByDescending { it.publishedAt }
    }

    override fun score(item: MarketNews): Int {
        return sourceReputation.priorityOf(item.source) +
                contentDepthScore(item) +
                categoryScore(item)
    }

    private fun contentDepthScore(item: MarketNews): Int {
        val contentLength = item.content.trim().length
        return when {
            contentLength >= LONG_ARTICLE_LENGTH -> 20
            contentLength >= ARTICLE_LENGTH -> 12
            contentLength >= SUMMARY_LENGTH -> 6
            sourceReputation.acceptsShortSummary(item.source) -> 3
            else -> 0
        }
    }

    private fun categoryScore(item: MarketNews): Int {
        return when (item.category) {
            NewsCategory.ANNOUNCEMENT -> 8
            NewsCategory.RESEARCH -> 6
            NewsCategory.POLICY -> 5
            else -> 0
        }
    }

    companion object {
        private const val SUMMARY_LENGTH = 80
        private const val ARTICLE_LENGTH = 500
        private const val LONG_ARTICLE_LENGTH = 1200
    }
}
