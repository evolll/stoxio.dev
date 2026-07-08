package com.lamprism.stoxio.market.news.pipeline

/**
 * Per-run settings shared by every news pipeline stage.
 *
 * @author RollW
 */
data class NewsPipelineContext(
    val request: NewsPipelineRequest,
    val limit: Int,
) {

    val candidateLimit: Int = if (limit <= 0) {
        0
    } else {
        (limit * CANDIDATE_LIMIT_MULTIPLIER).coerceAtMost(MAX_CANDIDATE_LIMIT)
    }

    val contentProcessingLimit: Int = if (limit <= 0) {
        0
    } else {
        (limit * CONTENT_PROCESSING_LIMIT_MULTIPLIER)
            .coerceAtMost(MAX_CONTENT_PROCESSING_LIMIT)
            .coerceAtMost(candidateLimit)
    }

    companion object {
        private const val CANDIDATE_LIMIT_MULTIPLIER = 3
        private const val MAX_CANDIDATE_LIMIT = 50
        private const val CONTENT_PROCESSING_LIMIT_MULTIPLIER = 2
        private const val MAX_CONTENT_PROCESSING_LIMIT = 20
    }
}
