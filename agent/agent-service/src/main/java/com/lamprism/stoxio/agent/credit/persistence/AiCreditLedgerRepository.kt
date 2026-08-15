package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Persistence access for immutable AI credit ledger records.
 *
 * @author RollW
 */
@Repository
class AiCreditLedgerRepository(
    aiCreditLedgerDao: AiCreditLedgerDao,
) : CommonRepository<AiCreditLedgerEntity, Long>(aiCreditLedgerDao) {

    fun findByOperationReference(operationReference: String): AiCreditLedgerEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(AiCreditLedgerEntity_.operationReference), operationReference)
        }.orElse(null)

    fun listForUser(
        userId: Long,
        beforeCreatedAt: Instant?,
        beforeId: Long?,
        limit: Int,
    ): List<AiCreditLedgerEntity> =
        findAll(
            { root, _, cb ->
                val predicates = mutableListOf(
                    cb.equal(root.get(AiCreditLedgerEntity_.userId), userId),
                )
                if (beforeCreatedAt != null && beforeId != null) {
                    predicates.add(
                        cb.or(
                            cb.lessThan(root.get(AiCreditLedgerEntity_.createdAt), beforeCreatedAt),
                            cb.and(
                                cb.equal(root.get(AiCreditLedgerEntity_.createdAt), beforeCreatedAt),
                                cb.lessThan(root.get(AiCreditLedgerEntity_.id), beforeId),
                            ),
                        ),
                    )
                }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_PAGE_SIZE, MAX_PAGE_SIZE), USER_SORT),
        ).content

    companion object {
        private const val MIN_PAGE_SIZE = 1
        private const val MAX_PAGE_SIZE = 101
        private val USER_SORT = Sort.by(
            Sort.Order.desc(AiCreditLedgerEntity_.CREATED_AT),
            Sort.Order.desc(AiCreditLedgerEntity_.ID),
        )
    }
}
