package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import java.math.BigDecimal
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
        return holdingLotDao.findByUserIdAndInstrumentIdOrderByAcquiredDateAscIdAsc(userId, instrumentId.canonical)
    }

    fun replace(userId: Long, instrumentId: InstrumentId, lots: Sequence<HoldingLotEntity>) {
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(HoldingLotEntity_.userId), userId),
                cb.equal(root.get(HoldingLotEntity_.instrumentId), instrumentId.canonical),
            )
        }
        var persisted = 0
        for (lot in lots) {
            entityManager.persist(lot)
            persisted++
            if (persisted % WRITE_BATCH_SIZE == 0) {
                entityManager.flush()
                entityManager.clear()
            }
        }
        entityManager.flush()
        entityManager.clear()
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

    /**
     * Returns the number of active positions represented by open lots.
     */
    fun countActivePositions(): Long {
        val count = entityManager.createNativeQuery(
            """
            SELECT COUNT(*)
            FROM (
                SELECT 1
                FROM holding_lot
                WHERE quantity > 0
                GROUP BY user_id, instrument_id
            ) active_positions
            """.trimIndent(),
        ).singleResult as Number
        return count.toLong()
    }

    companion object {
        private const val WRITE_BATCH_SIZE = 100

        private val LOT_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.INSTRUMENT_ID,
            HoldingLotEntity_.ACQUIRED_DATE,
            HoldingLotEntity_.ID,
        )
    }

}
