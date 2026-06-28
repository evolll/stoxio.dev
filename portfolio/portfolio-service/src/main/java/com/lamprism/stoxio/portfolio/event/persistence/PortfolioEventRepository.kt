package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Access to user-specific portfolio events.
 *
 * @author RollW
 */
@Repository
class PortfolioEventRepository(
    portfolioEventDao: PortfolioEventDao,
) : CommonRepository<PortfolioEventEntity, Long>(portfolioEventDao) {
    fun findByUser(userId: Long, instrumentId: InstrumentId?): List<PortfolioEventEntity> {
        return findAll(
            { root, _, cb ->
                if (instrumentId == null) {
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId)
                } else {
                    cb.and(
                        cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                        cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                    )
                }
            },
            EVENT_SORT,
        )
    }

    fun findByUserAndInstrumentFrom(
        userId: Long,
        instrumentId: InstrumentId,
        fromDate: LocalDate,
    ): List<PortfolioEventEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                    cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThanOrEqualTo(root.get(PortfolioEventEntity_.eventDate), fromDate),
                )
            },
            EVENT_SORT,
        )
    }

    fun findByUserAndInstrumentBefore(
        userId: Long,
        instrumentId: InstrumentId,
        beforeDate: LocalDate,
    ): List<PortfolioEventEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                    cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                    cb.lessThan(root.get(PortfolioEventEntity_.eventDate), beforeDate),
                )
            },
            EVENT_SORT,
        )
    }

    fun findByUserAndInstrumentOnOrBefore(
        userId: Long,
        instrumentId: InstrumentId,
        onOrBeforeDate: LocalDate,
    ): List<PortfolioEventEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                    cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                    cb.lessThanOrEqualTo(root.get(PortfolioEventEntity_.eventDate), onOrBeforeDate),
                )
            },
            EVENT_SORT,
        )
    }

    fun existsBySourceInstrumentEventAndUser(
        sourceInstrumentEventId: String,
        userId: Long,
    ): Boolean {
        val events = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(PortfolioEventEntity_.sourceInstrumentEventId), sourceInstrumentEventId),
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                )
            },
            PageRequest.of(0, 1),
        )
        return events.hasContent()
    }

    fun findBySourceInstrumentEventAndUser(
        sourceInstrumentEventId: String,
        userId: Long,
    ): PortfolioEventEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(PortfolioEventEntity_.sourceInstrumentEventId), sourceInstrumentEventId),
                cb.equal(root.get(PortfolioEventEntity_.userId), userId),
            )
        }.orElse(null)
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun savePortfolioEvent(entity: PortfolioEventEntity): PortfolioEventEntity {
        return saveAndFlush(entity)
    }

    companion object {
        private val EVENT_SORT = Sort.by(
            Sort.Direction.ASC,
            PortfolioEventEntity_.EVENT_DATE,
            PortfolioEventEntity_.CREATED_AT,
        )
    }
}
