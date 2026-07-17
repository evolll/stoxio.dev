package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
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
        return holdingLotDao.findActiveUserIdsAfter(
            afterUserId,
            PageRequest.of(0, limit.coerceIn(MIN_LIMIT, MAX_LIMIT)),
        )
    }

    /**
     * Returns the number of active positions represented by open lots.
     */
    fun countActivePositions(): Long {
        return holdingLotDao.countActivePositions()
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500

        private val LOT_SORT = Sort.by(
            Sort.Direction.ASC,
            HoldingLotEntity_.INSTRUMENT_ID,
            HoldingLotEntity_.ACQUIRED_DATE,
            HoldingLotEntity_.ID,
        )
    }

}
