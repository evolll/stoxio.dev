package com.lamprism.stoxio.recommendation

/**
 * Resolution state for one structured recommendation reference.
 *
 * @author RollW
 */
enum class RecommendationCandidateResultStatus {
    FOUND,
    NOT_FOUND,
    STALE_REFERENCE,
    TYPE_MISMATCH,
    INVALID_REFERENCE,
}
