package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentType
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Persistence boundary for published recommendation editions.
 *
 * @author RollW
 */
@Component
class RecommendationEditionRepository(
    private val editionDao: RecommendationEditionDao,
) : CommonRepository<RecommendationEditionEntity, Long>(editionDao) {

    fun findByResourceId(resourceId: String): RecommendationEditionEntity? =
        editionDao.findByResourceId(resourceId).orElse(null)

    fun findExact(
        instrumentType: InstrumentType,
        dataDate: LocalDate,
        modelVersion: String,
    ): RecommendationEditionEntity? =
        editionDao.findByInstrumentTypeAndDataDateAndModelVersion(instrumentType, dataDate, modelVersion).orElse(null)

    fun findByDataDateRange(
        instrumentType: InstrumentType,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<RecommendationEditionEntity> =
        editionDao.findByInstrumentTypeAndDataDateBetweenOrderByDataDateAsc(instrumentType, startDate, endDate)
}
