package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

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
    fun recentByCode(code: InstrumentId, limit: Int): List<CandleEntity> =
        findAll(
            { root, _, cb ->
                cb.equal(root.get(CandleEntity_.code), code)
            },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, CandleEntity_.TRADE_DATE)),
        ).content.reversed()

    /**
     * Returns the bar for [code] on [date], or null if none is stored.
     */
    fun findByCodeAndDate(code: InstrumentId, date: LocalDate): CandleEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), code),
                cb.equal(root.get(CandleEntity_.tradeDate), date),
            )
        }.orElse(null)

    fun findByCodeAndDateRange(code: InstrumentId, start: LocalDate, end: LocalDate): List<CandleEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CandleEntity_.code), code),
                    cb.greaterThanOrEqualTo(root.get(CandleEntity_.tradeDate), start),
                    cb.lessThanOrEqualTo(root.get(CandleEntity_.tradeDate), end),
                )
            },
            Sort.by(Sort.Direction.ASC, CandleEntity_.TRADE_DATE),
        )

    /**
     * Whether a bar for [code] on [date] is already stored, used to guard against duplicate inserts.
     */
    fun existsByCodeAndDate(code: InstrumentId, date: LocalDate): Boolean =
        count { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), code),
                cb.equal(root.get(CandleEntity_.tradeDate), date),
            )
        } > 0

    /**
     * Saves [entity] only when no bar for the same code and trade date exists, so re-running
     * collection over an overlapping date range never produces duplicate rows. Returns null when a
     * bar already exists (nothing inserted).
     *
     * The existence check and insert are not atomic, so two concurrent fetches for the same
     * instrument can both pass the check and race to insert. The unique constraint on
     * (code, trade_date) is the real guard. This runs in its own transaction (REQUIRES_NEW) so a
     * losing insert rolls back only this transaction rather than poisoning the caller's (often
     * read-path) transaction.
     *
     * The constraint violation is deliberately NOT caught here: once saveAndFlush trips the
     * constraint this transaction is marked rollback-only, so catching it and returning normally
     * would make Spring throw UnexpectedRollbackException on commit. Instead the exception is left to
     * propagate, which lets Spring cleanly roll back this inner transaction and rethrow the original
     * exception; the caller treats a losing race as a no-op (the row it wanted now exists).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun saveCandle(entity: CandleEntity): CandleEntity? {
        if (existsByCodeAndDate(entity.code, entity.tradeDate)) {
            return null
        }
        return saveAndFlush(entity)
    }
}
