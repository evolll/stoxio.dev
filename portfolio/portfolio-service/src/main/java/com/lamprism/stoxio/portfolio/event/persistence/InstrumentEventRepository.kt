package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to market-level instrument events.
 *
 * @author RollW
 */
@Repository
class InstrumentEventRepository(
    instrumentEventDao: InstrumentEventDao,
) : CommonRepository<InstrumentEventEntity, Long>(instrumentEventDao) {
    fun findBySourceEvent(source: String, sourceEventKey: String): InstrumentEventEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(InstrumentEventEntity_.source), source),
                cb.equal(root.get(InstrumentEventEntity_.sourceEventKey), sourceEventKey),
            )
        }.orElse(null)
    }

    fun findByInstrument(instrumentId: InstrumentId): List<InstrumentEventEntity> {
        return findAll(
            { root, _, cb -> cb.equal(root.get(InstrumentEventEntity_.instrumentId), instrumentId.canonical) },
            EVENT_SORT,
        )
    }

    fun findByInstrumentFrom(instrumentId: InstrumentId, fromDate: LocalDate): List<InstrumentEventEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentEventEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThanOrEqualTo(root.get(InstrumentEventEntity_.effectiveDate), fromDate),
                )
            },
            EVENT_SORT,
        )
    }

    fun findDueOnOrBefore(date: LocalDate): List<InstrumentEventEntity> {
        return findAll(
            { root, _, cb ->
                cb.lessThanOrEqualTo(root.get(InstrumentEventEntity_.effectiveDate), date)
            },
            EVENT_SORT,
        )
    }

    companion object {
        private val EVENT_SORT = Sort.by(
            Sort.Direction.ASC,
            InstrumentEventEntity_.EFFECTIVE_DATE,
            InstrumentEventEntity_.CREATED_AT,
        )
    }
}
