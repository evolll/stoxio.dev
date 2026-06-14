package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the quote table. Each instrument keeps at most one row per day, the latest snapshot for
 * that date. Inserting a new quote on the same day replaces the previous one, so the table grows
 * proportionally to (instruments x days) rather than (instruments x collection runs). Rows are keyed
 * by the canonical instrument code ("TYPE.code").
 *
 * @author RollW
 */
@Component
class QuoteRepository(
    quoteDao: QuoteDao,
) : CommonRepository<QuoteEntity, String>(quoteDao) {

    /**
     * Returns the most recent snapshot for [code], or null if none is stored.
     */
    fun latestByCode(code: String): QuoteEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(QuoteEntity_.CODE), code) },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, QuoteEntity_.TS)),
        ).content.firstOrNull()

    /**
     * Returns the most recent quote for [code] whose timestamp falls on the same calendar day as
     * [timestamp], or null if none exists for that day.
     */
    fun findByCodeAndDate(code: String, timestamp: OffsetDateTime): QuoteEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get<String>(QuoteEntity_.CODE), code),
                cb.equal(
                    cb.function("date", LocalDate::class.java, root.get<OffsetDateTime>(QuoteEntity_.TS)),
                    cb.function("date", LocalDate::class.java, cb.literal(timestamp)),
                ),
            )
        }.orElse(null)

    /**
     * Upserts a quote for the current day: if a row for the same code already exists today, it is
     * replaced; otherwise a new row is inserted. This keeps at most one row per code per day so the
     * table grows as O(codes x days) instead of O(codes x collection runs).
     */
    fun saveQuote(entity: QuoteEntity): QuoteEntity {
        val existing = findByCodeAndDate(entity.code, entity.ts)
        if (existing != null) {
            existing.name = entity.name
            existing.last = entity.last
            existing.changePercent = entity.changePercent
            existing.currency = entity.currency
            existing.ts = entity.ts
            return save(existing)
        }
        return save(entity)
    }

    /**
     * Returns the total number of stored quote rows.
     */
    fun countAll(): Long = count()

    /**
     * Returns the timestamp of the newest stored quote across all instruments, or null when none is
     * stored. Backs the collection-freshness view in the admin API.
     */
    fun latestTimestamp(): OffsetDateTime? {
        val result = findAll(
            { root, query, cb ->
                query.orderBy(cb.desc(root.get<OffsetDateTime>(QuoteEntity_.TS)))
                cb.conjunction()
            },
            PageRequest.of(0, 1),
        ).content.firstOrNull()
        return result?.ts
    }
}
