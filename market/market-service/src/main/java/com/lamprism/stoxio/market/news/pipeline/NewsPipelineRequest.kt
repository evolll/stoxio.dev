package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.NewsCategory

/**
 * Defines the upstream news request that starts a pipeline run.
 *
 * @author RollW
 */
sealed interface NewsPipelineRequest {
    data class Category(val category: NewsCategory) : NewsPipelineRequest
    data class Instrument(val instrumentId: String) : NewsPipelineRequest
}
