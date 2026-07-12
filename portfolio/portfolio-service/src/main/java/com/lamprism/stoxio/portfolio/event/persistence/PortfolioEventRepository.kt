package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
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
    portfolioEventDao: PortfolioEventDao,
) : CommonRepository<PortfolioEventEntity, Long>(portfolioEventDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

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
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(String::class.java)
        val root = query.from(PortfolioEventEntity::class.java)
        val instrumentId = root.get<String>(PortfolioEventEntity_.instrumentId)
        val predicates = mutableListOf<Predicate>()
        predicates.add(criteriaBuilder.equal(root.get(PortfolioEventEntity_.userId), userId))
        afterInstrumentId?.let { after -> predicates.add(criteriaBuilder.greaterThan(instrumentId, after)) }
        query.select(instrumentId)
            .where(criteriaBuilder.and(*predicates.toTypedArray()))
            .orderBy(criteriaBuilder.asc(instrumentId))
            .distinct(true)
        return entityManager.createQuery(query)
            .setMaxResults(limit.coerceIn(MIN_LIMIT, MAX_LIMIT))
            .resultList
            .map { InstrumentId.parse(it) }
    }

    fun findInstrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> {
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(String::class.java)
        val root = query.from(PortfolioEventEntity::class.java)
        val instrumentId = root.get<String>(PortfolioEventEntity_.instrumentId)
        val predicates = mutableListOf<Predicate>()
        afterInstrumentId?.let { after -> predicates.add(criteriaBuilder.greaterThan(instrumentId, after)) }
        query.select(instrumentId)
            .where(criteriaBuilder.and(*predicates.toTypedArray()))
            .orderBy(criteriaBuilder.asc(instrumentId))
            .distinct(true)
        return entityManager.createQuery(query)
            .setMaxResults(limit.coerceIn(MIN_LIMIT, MAX_LIMIT))
            .resultList
            .map { InstrumentId.parse(it) }
    }

    fun findUserIdsBySourceInstrumentEventAfter(
        sourceInstrumentEventId: String,
        afterUserId: Long?,
        limit: Int,
    ): List<Long> {
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(Long::class.java)
        val root = query.from(PortfolioEventEntity::class.java)
        val userId = root.get<Long>(PortfolioEventEntity_.userId)
        val predicates = mutableListOf(
            criteriaBuilder.equal(root.get(PortfolioEventEntity_.sourceInstrumentEventId), sourceInstrumentEventId),
        )
        afterUserId?.let { after -> predicates.add(criteriaBuilder.greaterThan(userId, after)) }
        query.select(userId)
            .where(criteriaBuilder.and(*predicates.toTypedArray()))
            .orderBy(criteriaBuilder.asc(userId))
        return entityManager.createQuery(query)
            .setMaxResults(limit.coerceIn(MIN_LIMIT, MAX_LIMIT))
            .resultList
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
}
