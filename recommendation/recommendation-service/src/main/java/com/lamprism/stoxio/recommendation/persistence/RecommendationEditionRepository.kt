package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentType
import java.time.LocalDate
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Persistence boundary for published recommendation editions.
 *
 * @author RollW
 */
@Component
class RecommendationEditionRepository(
    editionDao: RecommendationEditionDao,
) : CommonRepository<RecommendationEditionEntity, Long>(editionDao) {

    fun findByResourceId(resourceId: String): RecommendationEditionEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get<String>(RecommendationEditionEntity_.resourceId), resourceId)
        }.orElse(null)

    fun findExact(
        instrumentType: InstrumentType,
        dataDate: LocalDate,
        modelVersion: String,
    ): RecommendationEditionEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get<InstrumentType>(RecommendationEditionEntity_.instrumentType), instrumentType),
                cb.equal(root.get<LocalDate>(RecommendationEditionEntity_.dataDate), dataDate),
                cb.equal(root.get<String>(RecommendationEditionEntity_.modelVersion), modelVersion),
            )
        }.orElse(null)

    fun findByDataDateRange(
        instrumentType: InstrumentType,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<RecommendationEditionEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<InstrumentType>(RecommendationEditionEntity_.instrumentType), instrumentType),
                    cb.between(root.get<LocalDate>(RecommendationEditionEntity_.dataDate), startDate, endDate),
                )
            },
            Sort.by(Sort.Order.asc(RecommendationEditionEntity_.DATA_DATE)),
        )
}
