package com.lamprism.stoxio.market.quote.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.storage.MarketDataStoragePolicy
import java.time.Instant
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the quote table. Each instrument keeps at most one row per trading day, the latest
 * snapshot for that day. Inserting a new quote on the same trade date replaces the previous one, so
 * the table grows proportionally to (instruments x days) rather than (instruments x collection
 * runs). Rows are keyed by the canonical instrument code ("TYPE.code") and the session [tradeDate].
 *
 * @author RollW
 */
@Component
class QuoteRepository(
    quoteDao: QuoteDao,
) : CommonRepository<QuoteEntity, Long>(quoteDao) {

    /**
     * Returns the most recent snapshot for [code], or null if none is stored.
     */
    fun latestByCode(code: InstrumentId): QuoteEntity? {
        if (!MarketDataStoragePolicy.shouldPersist(code)) {
            return null
        }
        return findAll(
            { root, _, cb -> cb.equal(root.get(QuoteEntity_.code), code) },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, QuoteEntity_.TRADE_DATE)),
        ).content.firstOrNull()
    }

    /**
     * Returns the stored quote for [code] on the session [tradeDate], or null if none exists.
     */
    fun findByCodeAndTradeDate(code: InstrumentId, tradeDate: LocalDate): QuoteEntity? {
        if (!MarketDataStoragePolicy.shouldPersist(code)) {
            return null
        }
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(QuoteEntity_.code), code),
                cb.equal(root.get(QuoteEntity_.tradeDate), tradeDate),
            )
        }.orElse(null)
    }

    /**
     * Upserts a quote for its trade date: if a row for the same code and trade date already exists it
     * is replaced; otherwise a new row is inserted. This keeps at most one row per code per trading
     * day so the table grows as O(codes x days) instead of O(codes x collection runs).
     *
     * Runs in its own transaction (REQUIRES_NEW) so a constraint violation rolls back only this write
     * rather than poisoning the caller's (often read-path) transaction.
     *
     * The find-then-insert is not atomic, so two concurrent fetches for the same instrument can race
     * to insert the first row of a day. The unique constraint on (code, trade_date) is the real guard.
     * A losing insert is deliberately NOT caught here: once saveAndFlush trips the constraint this
     * transaction is rollback-only, so catching it and continuing would make Spring throw
     * UnexpectedRollbackException on commit. The exception propagates instead, letting Spring cleanly
     * roll back this transaction; the caller catches it and retries via [updateExisting] in a fresh
     * transaction, applying this snapshot onto the row the winner just wrote.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun saveQuote(entity: QuoteEntity): QuoteEntity? {
        if (!MarketDataStoragePolicy.shouldPersist(entity.code)) {
            return null
        }
        val existing = findByCodeAndTradeDate(entity.code, entity.tradeDate)
        if (existing != null) {
            return save(copyInto(existing, entity))
        }
        return saveAndFlush(entity)
    }

    /**
     * Applies [entity]'s snapshot onto the already-stored row for the same code and trade date, used
     * by the caller to recover from a lost insert race. Runs in its own transaction so it is isolated
     * from the rolled-back insert attempt. Returns the stored row, or null if the row vanished between
     * the failed insert and this update (no row to apply onto).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun updateExisting(entity: QuoteEntity): QuoteEntity? {
        val existing = findByCodeAndTradeDate(entity.code, entity.tradeDate) ?: return null
        return save(copyInto(existing, entity))
    }

    override fun shouldPersist(entity: QuoteEntity): Boolean {
        return MarketDataStoragePolicy.shouldPersist(entity.code)
    }

    private fun copyInto(target: QuoteEntity, source: QuoteEntity): QuoteEntity {
        target.last = source.last
        target.changePercent = source.changePercent
        target.currency = source.currency
        target.ts = source.ts
        return target
    }

    /**
     * Returns the total number of stored quote rows.
     */
    fun findAllPaged(pageRequest: PageRequest): org.springframework.data.domain.Page<QuoteEntity> =
        findAll(
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.DESC, QuoteEntity_.TRADE_DATE)
            )
        )

    fun countAll(): Long = count()

    /**
     * Returns the timestamp of the newest stored quote across all instruments, or null when none is
     * stored. Backs the collection-freshness view in the admin API.
     */
    fun latestTimestamp(): Instant? {
        val result = findAll(
            { root, query, cb ->
                query.orderBy(cb.desc(root.get(QuoteEntity_.ts)))
                cb.conjunction()
            },
            PageRequest.of(0, 1),
        ).content.firstOrNull()
        return result?.ts
    }
}
