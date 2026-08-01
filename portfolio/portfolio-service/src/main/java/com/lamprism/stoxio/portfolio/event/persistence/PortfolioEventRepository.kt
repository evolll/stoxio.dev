package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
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
        return collectDistinctValues(
            limit = limit,
            sort = INSTRUMENT_SORT,
            specification = { root, _, cb ->
                val predicates = mutableListOf(cb.equal(root.get(PortfolioEventEntity_.userId), userId))
                afterInstrumentId?.let {
                    predicates.add(cb.greaterThan(root.get(PortfolioEventEntity_.instrumentId), it))
                }
                cb.and(*predicates.toTypedArray())
            },
            valueOf = PortfolioEventEntity::instrumentId,
        ).map { InstrumentId.parse(it) }
    }

    fun findInstrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> {
        return collectDistinctValues(
            limit = limit,
            sort = INSTRUMENT_SORT,
            specification = { root, _, cb ->
                val predicates = ArrayList<Predicate>()
                afterInstrumentId?.let {
                    predicates.add(cb.greaterThan(root.get(PortfolioEventEntity_.instrumentId), it))
                }
                if (predicates.isEmpty()) cb.conjunction() else cb.and(*predicates.toTypedArray())
            },
            valueOf = PortfolioEventEntity::instrumentId,
        ).map { InstrumentId.parse(it) }
    }

    fun findUserIdsBySourceInstrumentEventAfter(
        sourceInstrumentEventId: String,
        afterUserId: Long?,
        limit: Int,
    ): List<Long> {
        return collectDistinctValues(
            limit = limit,
            sort = USER_SORT,
            specification = { root, _, cb ->
                val predicates = mutableListOf(
                    cb.equal(
                        root.get(PortfolioEventEntity_.sourceInstrumentEventId),
                        sourceInstrumentEventId,
                    ),
                )
                afterUserId?.let {
                    predicates.add(cb.greaterThan(root.get(PortfolioEventEntity_.userId), it))
                }
                cb.and(*predicates.toTypedArray())
            },
            valueOf = PortfolioEventEntity::userId,
        )
    }

    fun findUserIdsAfter(afterUserId: Long?, limit: Int): List<Long> {
        return collectDistinctValues(
            limit = limit,
            sort = USER_SORT,
            specification = { root, _, cb ->
                afterUserId?.let { cb.greaterThan(root.get(PortfolioEventEntity_.userId), it) }
                    ?: cb.conjunction()
            },
            valueOf = PortfolioEventEntity::userId,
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
        val eventDate = root.get(PortfolioEventEntity_.eventDate)
        val createdAt = root.get(PortfolioEventEntity_.createdAt)
        val resourceId = root.get(PortfolioEventEntity_.resourceId)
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
        private const val DISTINCT_PAGE_SIZE = 500
        private val INSTRUMENT_SORT = Sort.by(
            Sort.Direction.ASC,
            PortfolioEventEntity_.INSTRUMENT_ID,
            PortfolioEventEntity_.RESOURCE_ID,
        )
        private val USER_SORT = Sort.by(
            Sort.Direction.ASC,
            PortfolioEventEntity_.USER_ID,
            PortfolioEventEntity_.RESOURCE_ID,
        )
    }

    private fun <V> collectDistinctValues(
        limit: Int,
        sort: Sort,
        specification: Specification<PortfolioEventEntity>,
        valueOf: (PortfolioEventEntity) -> V,
    ): List<V> {
        val normalizedLimit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
        val values = LinkedHashSet<V>(normalizedLimit)
        var pageNumber = 0
        while (values.size < normalizedLimit) {
            val page = findAll(
                specification,
                PageRequest.of(pageNumber, DISTINCT_PAGE_SIZE, sort),
            )
            page.content.forEach { values.add(valueOf(it)) }
            if (!page.hasNext()) {
                break
            }
            pageNumber++
        }
        return values.take(normalizedLimit)
    }
}
