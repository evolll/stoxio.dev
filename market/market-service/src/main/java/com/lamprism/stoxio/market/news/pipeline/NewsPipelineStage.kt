package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews

/**
 * One ordered step in the post-collection news pipeline.
 *
 * @author RollW
 */
interface NewsPipelineStage {

    fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews>
}
