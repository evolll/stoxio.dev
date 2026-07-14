package com.lamprism.stoxio.recommendation.pool

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.recommendation.RecommendationRecallReason

/**
 * One deduplicated candidate in a bounded recommendation refresh work pool.
 *
 * @author RollW
 */
data class RecommendationPoolCandidate(
    val instrumentId: InstrumentId,
    val instrumentName: String,
    val category: String? = null,
    val recallReasons: List<RecommendationRecallReason> = emptyList(),
)
