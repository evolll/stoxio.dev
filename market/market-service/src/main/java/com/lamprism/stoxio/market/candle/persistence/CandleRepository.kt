package com.lamprism.stoxio.market.candle.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.storage.MarketDataStoragePolicy
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the candle table, including the recent-bars lookup that backs the read API, the
 * idempotent writes that keep scheduled collection free of duplicate rows. Rows are keyed by the
 * canonical instrument id ("TYPE.REGION.code").
 *
 * @author RollW
 */
@Component
class CandleRepository(
    candleDao: CandleDao,
    private val jdbcTemplate: JdbcTemplate,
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

    fun findByCodesAndDateRange(
        codes: Collection<InstrumentId>,
        start: LocalDate,
        end: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<CandleEntity> {
        if (codes.isEmpty()) {
            return emptyList()
        }
        val persistentCodes = codes.distinct().filter { code -> shouldPersist(code, CandlePeriod.DAILY) }
        if (persistentCodes.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    root.get<InstrumentId>(CandleEntity_.code).`in`(persistentCodes),
                    cb.equal(root.get(CandleEntity_.period), CandlePeriod.DAILY),
                    cb.equal(root.get(CandleEntity_.adjustmentBasis), adjustmentBasis),
                    cb.greaterThanOrEqualTo(root.get(CandleEntity_.barAt), startOfDay(start)),
                    cb.lessThan(root.get(CandleEntity_.barAt), startOfDay(end.plusDays(1))),
                )
            },
            Sort.by(
                Sort.Order.asc(CandleEntity_.CODE),
                Sort.Order.asc(CandleEntity_.BAR_AT),
            ),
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
        val existing = findBySeriesKey(entity)
        if (existing != null) {
            if (entity.adjustmentBasis == CandleAdjustmentBasis.RAW || !applyRevision(existing, entity)) {
                return null
            }
            return saveAndFlush(existing)
        }
        return saveAndFlush(entity)
    }

    /**
     * Persists a historical series with one bounded JDBC batch per chunk. Raw observations remain
     * immutable on conflict; derived and adjusted series update only when their values changed.
     */
    @Transactional
    fun saveCandles(entities: Collection<CandleEntity>) {
        val uniqueEntities = LinkedHashMap<CandleSeriesKey, CandleEntity>(entities.size)
        for (entity in entities) {
            if (shouldPersist(entity)) {
                uniqueEntities[CandleSeriesKey.from(entity)] = entity
            }
        }
        if (uniqueEntities.isEmpty()) {
            return
        }
        val now = Timestamp.from(Instant.now())
        jdbcTemplate.batchUpdate(
            UPSERT_CANDLES_SQL,
            uniqueEntities.values,
            JDBC_BATCH_SIZE,
        ) { statement, entity ->
            statement.setString(1, entity.code.canonical)
            statement.setString(2, entity.period.name)
            statement.setObject(3, entity.barAt)
            statement.setString(4, entity.adjustmentBasis.name)
            statement.setBigDecimal(5, entity.open)
            statement.setBigDecimal(6, entity.high)
            statement.setBigDecimal(7, entity.low)
            statement.setBigDecimal(8, entity.close)
            statement.setLong(9, entity.volume)
            statement.setString(10, entity.currency)
            statement.setTimestamp(11, now)
            statement.setTimestamp(12, now)
        }
    }

    private fun findBySeriesKey(entity: CandleEntity): CandleEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(CandleEntity_.code), entity.code),
                cb.equal(root.get(CandleEntity_.period), entity.period),
                cb.equal(root.get(CandleEntity_.barAt), entity.barAt),
                cb.equal(root.get(CandleEntity_.adjustmentBasis), entity.adjustmentBasis),
            )
        }.orElse(null)
    }

    private fun applyRevision(
        existing: CandleEntity,
        incoming: CandleEntity,
    ): Boolean {
        if (existing.open == incoming.open &&
            existing.high == incoming.high &&
            existing.low == incoming.low &&
            existing.close == incoming.close &&
            existing.volume == incoming.volume &&
            existing.currency == incoming.currency
        ) {
            return false
        }
        existing.open = incoming.open
        existing.high = incoming.high
        existing.low = incoming.low
        existing.close = incoming.close
        existing.volume = incoming.volume
        existing.currency = incoming.currency
        return true
    }

    private data class CandleSeriesKey(
        val code: InstrumentId,
        val period: CandlePeriod,
        val barAt: OffsetDateTime,
        val adjustmentBasis: CandleAdjustmentBasis,
    ) {
        companion object {
            fun from(entity: CandleEntity): CandleSeriesKey = CandleSeriesKey(
                code = entity.code,
                period = entity.period,
                barAt = entity.barAt,
                adjustmentBasis = entity.adjustmentBasis,
            )
        }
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

    companion object {
        private const val JDBC_BATCH_SIZE = 500
        private const val UPSERT_CANDLES_SQL = """
            INSERT INTO candle (
                code, period, bar_at, adjustment_basis, open, high, low, close, volume, currency,
                created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (code, period, bar_at, adjustment_basis) DO UPDATE SET
                open = EXCLUDED.open,
                high = EXCLUDED.high,
                low = EXCLUDED.low,
                close = EXCLUDED.close,
                volume = EXCLUDED.volume,
                currency = EXCLUDED.currency,
                updated_at = EXCLUDED.updated_at
            WHERE candle.adjustment_basis <> 'RAW'
              AND (
                  candle.open IS DISTINCT FROM EXCLUDED.open OR
                  candle.high IS DISTINCT FROM EXCLUDED.high OR
                  candle.low IS DISTINCT FROM EXCLUDED.low OR
                  candle.close IS DISTINCT FROM EXCLUDED.close OR
                  candle.volume IS DISTINCT FROM EXCLUDED.volume OR
                  candle.currency IS DISTINCT FROM EXCLUDED.currency
              )
        """
    }
}
