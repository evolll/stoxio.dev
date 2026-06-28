package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import org.springframework.stereotype.Component

/**
 * Runs the ordered post-collection pipeline before news is persisted.
 *
 * @author RollW
 */
@Component
class NewsPipeline(
    private val stages: List<NewsPipelineStage>,
) {

    fun process(request: NewsPipelineRequest, limit: Int): List<MarketNews> {
        val context = NewsPipelineContext(request, limit)
        return process(emptyList(), context)
    }

    private fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        return stages.fold(items) { current, stage -> stage.process(current, context) }
    }
}
