package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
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
 * Access to market-level instrument events.
 *
 * @author RollW
 */
@Repository
class InstrumentEventRepository(
    instrumentEventDao: InstrumentEventDao,
) : CommonRepository<InstrumentEventEntity, Long>(instrumentEventDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findBySourceEvent(source: String, sourceEventKey: String): InstrumentEventEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(InstrumentEventEntity_.source), source),
                cb.equal(root.get(InstrumentEventEntity_.sourceEventKey), sourceEventKey),
            )
        }.orElse(null)
    }

    fun findByResourceId(resourceId: String): InstrumentEventEntity? =
        findOne { root, _, cb -> cb.equal(root.get(InstrumentEventEntity_.resourceId), resourceId) }.orElse(null)

    fun findByResourceIdForUpdate(resourceId: String): InstrumentEventEntity? {
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(InstrumentEventEntity::class.java)
        val root = query.from(InstrumentEventEntity::class.java)
        query.select(root)
            .where(criteriaBuilder.equal(root.get(InstrumentEventEntity_.resourceId), resourceId))
        return entityManager.createQuery(query)
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .setMaxResults(1)
            .resultList
            .firstOrNull()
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

    fun findDueBatch(
        date: LocalDate,
        afterEffectiveDate: LocalDate?,
        afterCreatedAt: Instant?,
        afterResourceId: String?,
        limit: Int,
    ): List<InstrumentEventEntity> {
        return findAll(
            { root, _, cb ->
                val predicates = mutableListOf(
                    cb.lessThanOrEqualTo(root.get(InstrumentEventEntity_.effectiveDate), date),
                )
                if (afterEffectiveDate != null && afterCreatedAt != null && afterResourceId != null) {
                    val effectiveDate = root.get<LocalDate>(InstrumentEventEntity_.effectiveDate)
                    val createdAt = root.get<Instant>(InstrumentEventEntity_.createdAt)
                    val resourceId = root.get<String>(InstrumentEventEntity_.resourceId)
                    predicates.add(
                        cb.or(
                            cb.greaterThan(effectiveDate, afterEffectiveDate),
                            cb.and(
                                cb.equal(effectiveDate, afterEffectiveDate),
                                cb.greaterThan(createdAt, afterCreatedAt),
                            ),
                            cb.and(
                                cb.equal(effectiveDate, afterEffectiveDate),
                                cb.equal(createdAt, afterCreatedAt),
                                cb.greaterThan(resourceId, afterResourceId),
                            ),
                        ),
                    )
                }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_BATCH_SIZE, MAX_BATCH_SIZE), EVENT_SORT),
        ).content
    }

    fun findDueByInstrumentBatch(
        instrumentId: InstrumentId,
        date: LocalDate,
        after: InstrumentEvent?,
        limit: Int,
    ): List<InstrumentEventEntity> {
        return findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                predicates.add(cb.equal(root.get(InstrumentEventEntity_.instrumentId), instrumentId.canonical))
                predicates.add(cb.lessThanOrEqualTo(root.get(InstrumentEventEntity_.effectiveDate), date))
                after?.let { cursor -> predicates.add(afterPredicate(root, cb, cursor)) }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_BATCH_SIZE, MAX_BATCH_SIZE), EVENT_SORT),
        ).content
    }

    private fun afterPredicate(
        root: Root<InstrumentEventEntity>,
        cb: CriteriaBuilder,
        cursor: InstrumentEvent,
    ): Predicate {
        val effectiveDate = root.get<LocalDate>(InstrumentEventEntity_.effectiveDate)
        val createdAt = root.get<Instant>(InstrumentEventEntity_.createdAt)
        val resourceId = root.get<String>(InstrumentEventEntity_.resourceId)
        return cb.or(
            cb.greaterThan(effectiveDate, cursor.effectiveDate),
            cb.and(
                cb.equal(effectiveDate, cursor.effectiveDate),
                cb.greaterThan(createdAt, cursor.createdAt),
            ),
            cb.and(
                cb.equal(effectiveDate, cursor.effectiveDate),
                cb.equal(createdAt, cursor.createdAt),
                cb.greaterThan(resourceId, cursor.id),
            ),
        )
    }

    companion object {
        private const val MIN_BATCH_SIZE = 1
        private const val MAX_BATCH_SIZE = 500

        private val EVENT_SORT = Sort.by(
            Sort.Direction.ASC,
            InstrumentEventEntity_.EFFECTIVE_DATE,
            InstrumentEventEntity_.CREATED_AT,
            InstrumentEventEntity_.RESOURCE_ID,
        )
    }
}
