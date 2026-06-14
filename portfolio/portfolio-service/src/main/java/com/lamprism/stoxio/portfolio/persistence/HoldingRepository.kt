package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import java.math.BigDecimal
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the holding table, including the per-user lookup that backs the book and analyzer, and
 * the FIFO lot lookup used when selling.
 *
 * @author RollW
 */
@Component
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
                    cb.equal(root.get<Long>(HoldingEntity_.USER_ID), userId),
                    cb.greaterThan(root.get<BigDecimal>(HoldingEntity_.QUANTITY), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.DESC, HoldingEntity_.CREATE_TIME_COLUMN),
        )

    /**
     * Returns lots for [userId] and [symbol] in FIFO order (oldest buy date first), only those
     * with remaining quantity greater than zero.
     */
    fun findActiveLotsByUserAndSymbol(userId: Long, symbol: String): List<HoldingEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<Long>(HoldingEntity_.USER_ID), userId),
                    cb.equal(root.get<String>(HoldingEntity_.SYMBOL), symbol),
                    cb.greaterThan(root.get<BigDecimal>(HoldingEntity_.QUANTITY), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.ASC, HoldingEntity_.BUY_DATE, HoldingEntity_.CREATE_TIME_COLUMN),
        )

    /**
     * Returns the total number of stored holdings. Exposes the protected base count so the admin
     * overview can report it without reaching into persistence internals.
     */
    fun countAll(): Long = count()
}
