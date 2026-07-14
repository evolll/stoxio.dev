package com.lamprism.stoxio.recommendation.pool

import com.lamprism.stoxio.market.InstrumentType

/**
 * Builds a bounded, deduplicated work pool for one instrument type.
 *
 * @author RollW
 */
interface RecommendationPoolBuilder {
    fun build(instrumentType: InstrumentType): List<RecommendationPoolCandidate>
}
