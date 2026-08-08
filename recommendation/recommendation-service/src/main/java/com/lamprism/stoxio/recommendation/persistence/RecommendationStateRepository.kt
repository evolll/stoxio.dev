package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentType
import org.springframework.stereotype.Component

/**
 * Persistence boundary for current recommendation state.
 *
 * @author RollW
 */
@Component
class RecommendationStateRepository(
    stateDao: RecommendationStateDao,
) : CommonRepository<RecommendationStateEntity, Long>(stateDao) {

    fun findByInstrumentType(instrumentType: InstrumentType): RecommendationStateEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get<InstrumentType>(RecommendationStateEntity_.instrumentType), instrumentType)
        }.orElse(null)
}
