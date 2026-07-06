package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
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

    fun findActiveInstrumentIds(): List<InstrumentId> {
        return findAll(
            { root, _, cb -> cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO) },
            Sort.by(Sort.Direction.ASC, HoldingLotEntity_.INSTRUMENT_ID),
        )
            .map { InstrumentId.parse(it.instrumentId) }
            .distinctBy { it.canonical }
    }

    /**
     * Returns the number of active positions represented by open lots.
     */
    fun countActivePositions(): Long {
        return findAll(
            { root, _, cb -> cb.greaterThan(root.get(HoldingLotEntity_.quantity), BigDecimal.ZERO) },
            Sort.by(Sort.Direction.ASC, HoldingLotEntity_.USER_ID, HoldingLotEntity_.INSTRUMENT_ID),
        )
            .map { PositionKey(it.userId, it.instrumentId) }
            .distinct()
            .size
            .toLong()
    }

    companion object {
        private val LOT_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.INSTRUMENT_ID,
            HoldingLotEntity_.ACQUIRED_DATE,
            HoldingLotEntity_.ID,
        )
    }

    private data class PositionKey(
        val userId: Long,
        val instrumentId: String,
    )
}
