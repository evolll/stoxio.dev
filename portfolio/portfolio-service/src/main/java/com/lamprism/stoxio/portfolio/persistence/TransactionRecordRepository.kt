package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the transaction_record table. Transactions are append-only: each buy or sell creates a
 * new row that is never updated.
 *
 * @author RollW
 */
@Component
class TransactionRecordRepository(
    transactionRecordDao: TransactionRecordDao,
) : CommonRepository<TransactionRecordEntity, String>(transactionRecordDao) {

    /**
     * Returns all transactions for [userId] and [symbol], oldest first (FIFO order).
     */
    fun findByUserAndSymbol(userId: Long, symbol: String): List<TransactionRecordEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<Long>(TransactionRecordEntity_.USER_ID), userId),
                    cb.equal(root.get<String>(TransactionRecordEntity_.SYMBOL), symbol),
                )
            },
            Sort.by(Sort.Direction.ASC, TransactionRecordEntity_.TX_DATE),
        )

    /**
     * Returns every transaction for [userId] across all instruments, oldest first, so the daily P/L
     * backfiller can rebuild each instrument's held-quantity timeline from the full trade history
     * rather than from currently active lots.
     */
    fun findByUser(userId: Long): List<TransactionRecordEntity> =
        findAll(
            { root, _, cb ->
                cb.equal(root.get<Long>(TransactionRecordEntity_.USER_ID), userId)
            },
            Sort.by(Sort.Direction.ASC, TransactionRecordEntity_.TX_DATE),
        )
}
