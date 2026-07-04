package com.lamprism.stoxio.market.candle.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.storage.MarketDataStoragePolicy
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the candle table, including the recent-bars lookup that backs the read API, the
 * idempotent insert that keeps scheduled collection free of duplicate rows, and retention cleanup
 * that bounds table growth. Rows are keyed by the canonical instrument id ("TYPE.REGION.code").
 *
 * @author RollW
 */
@Component
class CandleRepository(
    candleDao: CandleDao,
) : CommonRepository<CandleEntity, Long>(candleDao) {

    /**
     * Returns up to [limit] most recent bars for [code], oldest first.
     *
     * The query orders newest first and caps with page size so only the tail of history is read,
     * then the result is reversed in code so callers receive bars in chronological order, which is
     * the shape charts and the domain model expect.
     */
    fun recentByCode(
        code: InstrumentId,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): List<CandleEntity> = recentByCode(
        code = code,
        period = CandlePeriod.DAILY,
        limit = limit,
        adjustmentBasis = adjustmentBasis,
    )

    fun recentByCode(
        code: InstrumentId,
        period: CandlePeriod,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): List<CandleEntity> {
        if (!shouldPersist(code, period)) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CandleEntity_.code), code),
                    cb.equal(root.get(CandleEntity_.period), period),
                    cb.equal(root.get(CandleEntity_.adjustmentBasis), adjustmentBasis),
                )
            },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, CandleEntity_.BAR_AT)),
        ).content.reversed()
    }

    /**
     * Returns the bar for [code] on [date], or null if none is stored.
     */
    fun findByCodeAndDate(
        code: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): CandleEntity? {
        if (!shouldPersist(code, CandlePeriod.DAILY)) {
            return null
        }
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), code),
                cb.equal(root.get(CandleEntity_.period), CandlePeriod.DAILY),
                cb.equal(root.get(CandleEntity_.barAt), startOfDay(date)),
                cb.equal(root.get(CandleEntity_.adjustmentBasis), adjustmentBasis),
            )
        }.orElse(null)
    }

    fun findByCodeAndDateRange(
        code: InstrumentId,
        start: LocalDate,
        end: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): List<CandleEntity> = findByCodeAndPeriodRange(
        code = code,
        period = CandlePeriod.DAILY,
        start = start,
        end = end,
        adjustmentBasis = adjustmentBasis,
    )

    fun findByCodeAndPeriodRange(
        code: InstrumentId,
        period: CandlePeriod,
        start: LocalDate,
        end: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): List<CandleEntity> {
        if (!shouldPersist(code, period)) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CandleEntity_.code), code),
                    cb.equal(root.get(CandleEntity_.period), period),
                    cb.equal(root.get(CandleEntity_.adjustmentBasis), adjustmentBasis),
                    cb.greaterThanOrEqualTo(root.get(CandleEntity_.barAt), startOfDay(start)),
                    cb.lessThan(root.get(CandleEntity_.barAt), startOfDay(end.plusDays(1))),
                )
            },
            Sort.by(Sort.Direction.ASC, CandleEntity_.BAR_AT),
        )
    }

    /**
     * Whether a bar for [code] on [date] is already stored, used to guard against duplicate inserts.
     */
    fun existsByCodeAndDate(
        code: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        if (!shouldPersist(code, CandlePeriod.DAILY)) {
            return false
        }
        return count { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), code),
                cb.equal(root.get(CandleEntity_.period), CandlePeriod.DAILY),
                cb.equal(root.get(CandleEntity_.barAt), startOfDay(date)),
                cb.equal(root.get(CandleEntity_.adjustmentBasis), adjustmentBasis),
            )
        } > 0
    }

    fun existsBySeriesKey(entity: CandleEntity): Boolean {
        if (!shouldPersist(entity)) {
            return false
        }
        return count { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), entity.code),
                cb.equal(root.get(CandleEntity_.period), entity.period),
                cb.equal(root.get(CandleEntity_.barAt), entity.barAt),
                cb.equal(root.get(CandleEntity_.adjustmentBasis), entity.adjustmentBasis),
            )
        } > 0
    }

    /**
     * Saves [entity] only when no bar for the same series key exists, so re-running collection over
     * an overlapping range never produces duplicate rows. Returns null when a bar already exists
     * (nothing inserted).
     *
     * The existence check and insert are not atomic, so two concurrent fetches for the same
     * instrument can both pass the check and race to insert. The unique constraint on
     * (code, period, bar_at, adjustment_basis) is the real guard. This runs in its own transaction
     * (REQUIRES_NEW) so a losing insert rolls back only this transaction rather than poisoning the
     * caller's (often read-path) transaction.
     *
     * The constraint violation is deliberately NOT caught here: once saveAndFlush trips the
     * constraint this transaction is marked rollback-only, so catching it and returning normally
     * would make Spring throw UnexpectedRollbackException on commit. Instead the exception is left to
     * propagate, which lets Spring cleanly roll back this inner transaction and rethrow the original
     * exception; the caller treats a losing race as a no-op (the row it wanted now exists).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun saveCandle(entity: CandleEntity): CandleEntity? {
        if (!shouldPersist(entity)) {
            return null
        }
        if (existsBySeriesKey(entity)) {
            return null
        }
        return saveAndFlush(entity)
    }

    override fun shouldPersist(entity: CandleEntity): Boolean {
        return shouldPersist(entity.code, entity.period)
    }

    private fun shouldPersist(code: InstrumentId, period: CandlePeriod): Boolean {
        return MarketDataStoragePolicy.shouldPersist(code) && CandleStoragePolicy.shouldPersist(period)
    }

    private fun startOfDay(date: LocalDate): OffsetDateTime {
        return date.atStartOfDay().atOffset(ZoneOffset.UTC)
    }
}
