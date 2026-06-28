package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to current holding snapshots.
 *
 * @author RollW
 */
@Repository
class HoldingRepository(
    private val holdingDao: HoldingDao,
) : CommonRepository<HoldingEntity, Long>(holdingDao) {

    /**
     * Returns every holding snapshot owned by [userId] with remaining quantity, newest first.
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

    fun findByUserAndInstrument(userId: Long, instrumentId: InstrumentId): HoldingEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(HoldingEntity_.userId), userId),
                cb.equal(root.get(HoldingEntity_.instrumentId), instrumentId.canonical),
            )
        }.orElse(null)

    fun findByUserAndInstrumentForUpdate(userId: Long, instrumentId: InstrumentId): HoldingEntity? {
        return holdingDao.findByUserIdAndInstrumentId(userId, instrumentId.canonical).orElse(null)
    }

    fun findActiveByInstrument(instrumentId: InstrumentId): List<HoldingEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(HoldingEntity_.instrumentId), instrumentId.canonical),
                    cb.greaterThan(root.get(HoldingEntity_.quantity), BigDecimal.ZERO),
                )
            },
            Sort.by(Sort.Direction.ASC, HoldingEntity_.USER_ID),
        )
    }

    fun findActiveInstrumentIds(): List<InstrumentId> {
        return findAll(
            { root, _, cb -> cb.greaterThan(root.get(HoldingEntity_.quantity), BigDecimal.ZERO) },
            Sort.by(Sort.Direction.ASC, HoldingEntity_.INSTRUMENT_ID),
        )
            .map { InstrumentId.parse(it.instrumentId) }
            .distinctBy { it.canonical }
    }

    fun findActiveByUserAndInstrument(userId: Long, instrumentId: InstrumentId): HoldingEntity? {
        val holding = findByUserAndInstrument(userId, instrumentId) ?: return null
        if (holding.quantity <= BigDecimal.ZERO) {
            return null
        }
        return holding
    }

    /**
     * Returns the total number of stored holdings. Exposes the protected base count so the admin
     * overview can report it without reaching into persistence internals.
     */
    fun countAll(): Long = count()
}
