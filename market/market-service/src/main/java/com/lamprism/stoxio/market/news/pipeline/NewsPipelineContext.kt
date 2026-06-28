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

    companion object {
        private const val CANDIDATE_LIMIT_MULTIPLIER = 3
        private const val MAX_CANDIDATE_LIMIT = 50
    }
}
