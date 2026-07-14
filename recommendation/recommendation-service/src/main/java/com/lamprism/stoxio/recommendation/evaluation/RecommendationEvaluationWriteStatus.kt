package com.lamprism.stoxio.recommendation.evaluation

/**
 * Outcome of one forward-evaluation persistence request.
 *
 * @author RollW
 */
enum class RecommendationEvaluationWriteStatus {
    UPDATED,
    UNCHANGED,
    NOT_FOUND,
    CANDIDATE_NOT_FOUND,
    CONCURRENT_UPDATE_FAILED,
}
