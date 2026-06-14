package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the candle table, including the recent-bars lookup that backs the read API, the
 * idempotent insert that keeps scheduled collection free of duplicate rows, and retention cleanup
 * that bounds table growth. Rows are keyed by the canonical instrument code ("TYPE.code").
 *
 * @author RollW
 */
@Component
class CandleRepository(
    candleDao: CandleDao,
) : CommonRepository<CandleEntity, String>(candleDao) {

    /**
     * Returns up to [limit] most recent bars for [code], oldest first.
     *
     * The query orders newest first and caps with page size so only the tail of history is read,
     * then the result is reversed in code so callers receive bars in chronological order, which is
     * the shape charts and the domain model expect.
     */
    fun recentByCode(code: String, limit: Int): List<CandleEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(CandleEntity_.CODE), code) },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, CandleEntity_.TRADE_DATE)),
        ).content.reversed()

    /**
     * Returns the bar for [code] on [date], or null if none is stored.
     */
    fun findByCodeAndDate(code: String, date: LocalDate): CandleEntity? =
        findOne(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<String>(CandleEntity_.CODE), code),
                    cb.equal(root.get<LocalDate>(CandleEntity_.TRADE_DATE), date),
                )
            },
        ).orElse(null)

    fun findByCodeAndDateRange(code: String, start: LocalDate, end: LocalDate): List<CandleEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<String>(CandleEntity_.CODE), code),
                    cb.greaterThanOrEqualTo(root.get(CandleEntity_.TRADE_DATE), start),
                    cb.lessThanOrEqualTo(root.get(CandleEntity_.TRADE_DATE), end),
                )
            },
            Sort.by(Sort.Direction.ASC, CandleEntity_.TRADE_DATE),
        )

    /**
     * Whether a bar for [code] on [date] is already stored, used to guard against duplicate inserts.
     */
    fun existsByCodeAndDate(code: String, date: LocalDate): Boolean =
        count { root, _, cb ->
            cb.and(
                cb.equal(root.get<String>(CandleEntity_.CODE), code),
                cb.equal(root.get<LocalDate>(CandleEntity_.TRADE_DATE), date),
            )
        } > 0

    /**
     * Saves [entity] only when no bar for the same code and trade date exists, so re-running
     * collection over an overlapping date range never produces duplicate rows.
     */
    fun saveCandle(entity: CandleEntity): CandleEntity? {
        if (existsByCodeAndDate(entity.code, entity.tradeDate)) {
            return null
        }
        return save(entity)
    }
}
