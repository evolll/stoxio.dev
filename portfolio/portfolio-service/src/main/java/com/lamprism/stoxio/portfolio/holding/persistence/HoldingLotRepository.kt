package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import java.math.BigDecimal
import java.util.LinkedHashSet
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to active holding lots.
 *
 * @author RollW
 */
@Repository
class HoldingLotRepository(
    private val holdingLotDao: HoldingLotDao,
) : CommonRepository<HoldingLotEntity, Long>(holdingLotDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    /**
     * Returns every active lot owned by [userId], oldest first inside each instrument.
     */
    fun findByUser(userId: Long): List<HoldingLotEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingLotEntity_.userId), userId),
                    cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO),
                )
            },
            LOT_SORT,
        )
    }

    fun findActiveByUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<HoldingLotEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingLotEntity_.userId), userId),
                    cb.equal(root.get(HoldingLotEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO),
                )
            },
            LOT_SORT,
        )
    }

    fun findByUserAndInstrumentForUpdate(userId: Long, instrumentId: InstrumentId): List<HoldingLotEntity> {
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(HoldingLotEntity::class.java)
        val root = query.from(HoldingLotEntity::class.java)
        query.select(root)
            .where(
                criteriaBuilder.and(
                    criteriaBuilder.equal(root.get(HoldingLotEntity_.userId), userId),
                    criteriaBuilder.equal(root.get(HoldingLotEntity_.instrumentId), instrumentId.canonical),
                ),
            )
            .orderBy(
                criteriaBuilder.asc(root.get(HoldingLotEntity_.acquiredDate)),
                criteriaBuilder.asc(root.get(HoldingLotEntity_.id)),
            )
        return entityManager.createQuery(query)
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .resultList
    }

    fun replace(userId: Long, instrumentId: InstrumentId, lots: Iterable<HoldingLotEntity>) {
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(HoldingLotEntity_.userId), userId),
                cb.equal(root.get(HoldingLotEntity_.instrumentId), instrumentId.canonical),
            )
        }
        saveAll(lots)
    }

    fun findActiveByInstrument(instrumentId: InstrumentId): List<HoldingLotEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingLotEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO),
                )
            },
            LOT_SORT,
        )
    }

    fun findActiveInstrumentIdsByUser(userId: Long): List<InstrumentId> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingLotEntity_.userId), userId),
                    cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.ASC, HoldingLotEntity_.INSTRUMENT_ID),
        ).map { InstrumentId.parse(it.instrumentId) }.distinctBy { it.canonical }
    }

    fun findActiveUserIdsAfter(afterUserId: Long?, limit: Int): List<Long> {
        val normalizedLimit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
        val userIds = LinkedHashSet<Long>(normalizedLimit)
        var pageNumber = 0
        while (userIds.size < normalizedLimit) {
            val page = findAll(
                { root, _, cb ->
                    val predicates = mutableListOf(
                        cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO),
                    )
                    afterUserId?.let {
                        predicates.add(cb.greaterThan(root.get(HoldingLotEntity_.userId), it))
                    }
                    cb.and(*predicates.toTypedArray())
                },
                PageRequest.of(pageNumber, DISTINCT_PAGE_SIZE, USER_SORT),
            )
            page.content.forEach { userIds.add(it.userId) }
            if (!page.hasNext()) {
                break
            }
            pageNumber++
        }
        return userIds.take(normalizedLimit)
    }

    /**
     * Returns the number of active positions represented by open lots.
     */
    fun countActivePositions(): Long {
        val positions = LinkedHashSet<PositionKey>()
        var pageNumber = 0
        while (true) {
            val page = findAll(
                { root, _, cb -> cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO) },
                PageRequest.of(pageNumber, DISTINCT_PAGE_SIZE, POSITION_SORT),
            )
            page.content.forEach { positions.add(PositionKey(it.userId, it.instrumentId)) }
            if (!page.hasNext()) {
                break
            }
            pageNumber++
        }
        return positions.size.toLong()
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500
        private const val DISTINCT_PAGE_SIZE = 500

        private val LOT_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.INSTRUMENT_ID,
            HoldingLotEntity_.ACQUIRED_DATE,
            HoldingLotEntity_.ID,
        )
        private val USER_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.USER_ID,
            HoldingLotEntity_.ID,
        )
        private val POSITION_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.USER_ID,
            HoldingLotEntity_.INSTRUMENT_ID,
            HoldingLotEntity_.ID,
        )
    }

    private data class PositionKey(
        val userId: Long,
        val instrumentId: String,
    )

}
