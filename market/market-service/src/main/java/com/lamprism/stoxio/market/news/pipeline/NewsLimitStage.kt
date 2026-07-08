package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Applies the final caller-visible limit after candidate cleanup and quality filtering.
 *
 * @author RollW
 */
@Component
@Order(60)
class NewsLimitStage(
    private val articleRanker: NewsArticleRanker,
) : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        if (context.limit <= 0) {
            return emptyList()
        }
        val selected = when (context.request) {
            is NewsPipelineRequest.Instrument -> instrumentSelection(items, context.limit)
            is NewsPipelineRequest.Category -> articleRanker.best(items, context.limit)
        }
        return articleRanker.newestFirst(selected)
    }

    private fun instrumentSelection(items: List<MarketNews>, limit: Int): List<MarketNews> {
        val selected = mutableListOf<MarketNews>()
        takeCategory(items, selected, NewsCategory.ANNOUNCEMENT, ANNOUNCEMENT_LIMIT, limit)
        takeCategory(items, selected, NewsCategory.RESEARCH, RESEARCH_LIMIT, limit)
        takeCategory(items, selected, NewsCategory.POLICY, POLICY_LIMIT, limit)
        val remaining = items.filter { item -> selected.none { it.id == item.id } }
        selected += articleRanker.best(remaining, limit - selected.size)
        return articleRanker.best(selected, limit)
    }

    private fun takeCategory(
        items: List<MarketNews>,
        selected: MutableList<MarketNews>,
        category: NewsCategory,
        limit: Int,
        totalLimit: Int,
    ) {
        val remaining = limit.coerceAtMost(MAX_CATEGORY_LIMIT).coerceAtMost(totalLimit - selected.size)
        if (remaining <= 0) {
            return
        }
        selected += articleRanker.best(items.filter { it.category == category }, remaining)
    }

    companion object {
        private const val MAX_CATEGORY_LIMIT = 2
        private const val ANNOUNCEMENT_LIMIT = 2
        private const val RESEARCH_LIMIT = 2
        private const val POLICY_LIMIT = 1
    }
}
