package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to the holding table, including the per-user lookup that backs the book and analyzer, and
 * the FIFO lot lookup used when selling.
 *
 * @author RollW
 */
@Repository
class HoldingRepository(
    holdingDao: HoldingDao,
) : CommonRepository<HoldingEntity, String>(holdingDao) {

    /**
     * Returns every holding owned by [userId] with remaining quantity, newest first.
     */
    fun findByUser(userId: Long): List<HoldingEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingEntity_.userId), userId),
                    cb.greaterThan(root.get(HoldingEntity_.quantity), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.DESC, HoldingEntity_.CREATED_AT),
        )

    /**
     * Returns lots for [userId] and [instrumentId] in FIFO order (oldest buy date first), only those
     * with remaining quantity greater than zero.
     */
    fun findActiveLotsByUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<HoldingEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingEntity_.userId), userId),
                    cb.equal(root.get(HoldingEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThan(root.get(HoldingEntity_.quantity), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.ASC, HoldingEntity_.BUY_DATE, HoldingEntity_.CREATED_AT),
        )

    /**
     * Returns the total number of stored holdings. Exposes the protected base count so the admin
     * overview can report it without reaching into persistence internals.
     */
    fun countAll(): Long = count()
}
