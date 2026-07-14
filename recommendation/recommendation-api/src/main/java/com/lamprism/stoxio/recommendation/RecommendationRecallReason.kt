package com.lamprism.stoxio.recommendation

/**
 * A structured reason why an instrument entered the recommendation pool.
 *
 * @author RollW
 */
data class RecommendationRecallReason(
    val type: RecommendationRecallType = RecommendationRecallType.INDEX_CONSTITUENT,
    val source: String = "",
    val sourceReference: String? = null,
)
