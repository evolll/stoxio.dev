package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import java.time.Instant
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to user-specific portfolio events.
 *
 * @author RollW
 */
@Repository
class PortfolioEventRepository(
    private val portfolioEventDao: PortfolioEventDao,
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

    fun findFirstByUserAndInstrument(userId: Long, instrumentId: InstrumentId): PortfolioEventEntity? {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                    cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                )
            },
            PageRequest.of(0, 1, EVENT_SORT),
        ).content.firstOrNull()
    }

    fun findFirstByInstrument(instrumentId: InstrumentId): PortfolioEventEntity? {
        return findAll(
            { root, _, cb -> cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical) },
            PageRequest.of(0, 1, EVENT_SORT),
        ).content.firstOrNull()
    }

    fun findInstrumentIdsByUserAfter(
        userId: Long,
        afterInstrumentId: String?,
        limit: Int,
    ): List<InstrumentId> {
        return portfolioEventDao.findInstrumentIdsByUserAfter(
            userId,
            afterInstrumentId,
            page(limit),
        ).map { InstrumentId.parse(it) }
    }

    fun findInstrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> {
        return portfolioEventDao.findInstrumentIdsAfter(
            afterInstrumentId,
            page(limit),
        ).map { InstrumentId.parse(it) }
    }

    fun findUserIdsBySourceInstrumentEventAfter(
        sourceInstrumentEventId: String,
        afterUserId: Long?,
        limit: Int,
    ): List<Long> {
        return portfolioEventDao.findUserIdsBySourceInstrumentEventAfter(
            sourceInstrumentEventId,
            afterUserId,
            page(limit),
        )
    }

    fun findByUserAndInstrumentAfter(
        userId: Long,
        instrumentId: InstrumentId,
        after: PortfolioEvent?,
        limit: Int,
    ): List<PortfolioEventEntity> {
        return findAll(
            { root, _, cb ->
                val predicates = mutableListOf(
                    cb.equal(root.get(PortfolioEventEntity_.userId), userId),
                    cb.equal(root.get(PortfolioEventEntity_.instrumentId), instrumentId.canonical),
                )
                after?.let { cursor -> predicates.add(afterPredicate(root, cb, cursor)) }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT), EVENT_SORT),
        ).content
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

    private fun afterPredicate(
        root: Root<PortfolioEventEntity>,
        cb: CriteriaBuilder,
        cursor: PortfolioEvent,
    ): Predicate {
        val eventDate = root.get<LocalDate>(PortfolioEventEntity_.eventDate)
        val createdAt = root.get<Instant>(PortfolioEventEntity_.createdAt)
        val resourceId = root.get<String>(PortfolioEventEntity_.resourceId)
        return cb.or(
            cb.greaterThan(eventDate, cursor.eventDate),
            cb.and(
                cb.equal(eventDate, cursor.eventDate),
                cb.greaterThan(createdAt, cursor.createdAt),
            ),
            cb.and(
                cb.equal(eventDate, cursor.eventDate),
                cb.equal(createdAt, cursor.createdAt),
                cb.greaterThan(resourceId, cursor.id),
            ),
        )
    }

    companion object {
        private val EVENT_SORT = Sort.by(
            Sort.Direction.ASC,
            PortfolioEventEntity_.EVENT_DATE,
            PortfolioEventEntity_.CREATED_AT,
            PortfolioEventEntity_.RESOURCE_ID,
        )

        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500
    }

    private fun page(limit: Int): PageRequest {
        return PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT))
    }
}
