package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Bounds expensive article-body fetching to the best likely candidates.
 *
 * @author RollW
 */
@Component
@Order(30)
class NewsCandidateSelectionStage(
    private val articleRanker: NewsArticleRanker,
) : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        return articleRanker.newestFirst(articleRanker.best(items, context.contentProcessingLimit))
    }
}
