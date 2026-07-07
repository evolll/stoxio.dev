package com.lamprism.stoxio.portfolio.trade.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import java.time.OffsetDateTime
import org.springframework.data.domain.PageRequest as SpringPageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Repository

/**
 * Access to trade records.
 *
 * @author RollW
 */
@Repository
class TradeRepository(
    tradeDao: TradeDao,
) : CommonRepository<TradeEntity, Long>(tradeDao) {
    fun findByResourceIdAndUserId(resourceId: String, userId: Long): TradeEntity? {
        return findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(TradeEntity_.resourceId), resourceId),
                cb.equal(root.get(TradeEntity_.userId), userId),
            )
        }.orElse(null)
    }

    fun findByResourceId(resourceId: String): TradeEntity? {
        return findOne { root, _, cb ->
            cb.equal(root.get(TradeEntity_.resourceId), resourceId)
        }.orElse(null)
    }

    fun findPending(limit: Int): List<TradeEntity> {
        val normalizedLimit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
        return findAll(
            { root, _, cb ->
                cb.or(
                    cb.equal(root.get(TradeEntity_.status), TradeStatus.PENDING_PRICE),
                    cb.equal(root.get(TradeEntity_.status), TradeStatus.PENDING_FX),
                )
            },
            SpringPageRequest.of(0, normalizedLimit, PENDING_SORT),
        ).content
    }

    fun findByUserId(
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
        limit: Int?,
    ): List<TradeEntity> {
        val specification = filter(userId, instrumentId, side, status, startTime, endTime)
        val normalizedLimit = limit?.coerceIn(MIN_LIMIT, MAX_LIMIT) ?: return findAll(specification, LIST_SORT)
        return findAll(specification, SpringPageRequest.of(0, normalizedLimit, LIST_SORT)).content
    }

    fun findByUserId(
        userId: Long,
        pageRequest: PageRequest,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Page<TradeEntity> {
        val springPage = findAll(
            filter(userId, instrumentId, side, status, startTime, endTime),
            SpringPageRequest.of(pageRequest.page, pageRequest.size, LIST_SORT),
        )
        return Page(
            content = springPage.content,
            page = springPage.number,
            size = springPage.size,
            total = springPage.totalElements,
        )
    }

    fun findSettledByUserId(userId: Long): List<TradeEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(TradeEntity_.userId), userId),
                    cb.equal(root.get(TradeEntity_.status), TradeStatus.SETTLED),
                )
            },
            SETTLED_SORT,
        )
    }

    fun findSettledByUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<TradeEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(TradeEntity_.userId), userId),
                    cb.equal(root.get(TradeEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(TradeEntity_.status), TradeStatus.SETTLED),
                )
            },
            SETTLED_SORT,
        )
    }

    fun findSettledByInstrument(instrumentId: InstrumentId): List<TradeEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(TradeEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(TradeEntity_.status), TradeStatus.SETTLED),
                )
            },
            SETTLED_SORT,
        )
    }

    fun findSettledInstrumentIds(): List<InstrumentId> {
        return findAll(
            { root, _, cb -> cb.equal(root.get(TradeEntity_.status), TradeStatus.SETTLED) },
            Sort.by(Sort.Direction.ASC, TradeEntity_.INSTRUMENT_ID),
        )
            .map { InstrumentId.parse(it.instrumentId) }
            .distinctBy { it.canonical }
    }

    private fun filter(
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Specification<TradeEntity> {
        return Specification { root, _, cb ->
            filter(root, cb, userId, instrumentId, side, status, startTime, endTime)
        }
    }

    private fun filter(
        root: Root<TradeEntity>,
        cb: CriteriaBuilder,
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Predicate {
        val predicates = ArrayList<Predicate>()
        predicates.add(cb.equal(root.get(TradeEntity_.userId), userId))
        instrumentId?.let {
            predicates.add(cb.equal(root.get(TradeEntity_.instrumentId), it.canonical))
        }
        side?.let {
            predicates.add(cb.equal(root.get(TradeEntity_.side), it))
        }
        status?.let {
            predicates.add(cb.equal(root.get(TradeEntity_.status), it))
        }
        startTime?.let {
            predicates.add(cb.greaterThanOrEqualTo(root.get(TradeEntity_.tradedAt), it))
        }
        endTime?.let {
            predicates.add(cb.lessThanOrEqualTo(root.get(TradeEntity_.tradedAt), it))
        }
        return cb.and(*predicates.toTypedArray())
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val MAX_LIMIT = 500
        private val LIST_SORT = Sort.by(Sort.Direction.DESC, TradeEntity_.TRADED_AT, TradeEntity_.CREATED_AT)
        private val PENDING_SORT = Sort.by(Sort.Direction.ASC, TradeEntity_.UPDATED_AT, TradeEntity_.CREATED_AT)
        private val SETTLED_SORT = Sort.by(Sort.Direction.ASC, TradeEntity_.TRADED_AT, TradeEntity_.CREATED_AT)
    }
}
