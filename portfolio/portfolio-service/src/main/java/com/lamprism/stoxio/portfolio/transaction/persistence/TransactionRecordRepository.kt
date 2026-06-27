package com.lamprism.stoxio.portfolio.transaction.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to the transaction_record table. Transactions are append-only: each buy or sell creates a
 * new row that is never updated.
 *
 * @author RollW
 */
@Repository
class TransactionRecordRepository(
    transactionRecordDao: TransactionRecordDao,
) : CommonRepository<TransactionRecordEntity, String>(transactionRecordDao) {

    /**
     * Returns all transactions for [userId] and [instrumentId], oldest first (FIFO order).
     */
    fun findByUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<TransactionRecordEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(TransactionRecordEntity_.userId), userId),
                    cb.equal(root.get(TransactionRecordEntity_.instrumentId), instrumentId.canonical),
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
                cb.equal(root.get(TransactionRecordEntity_.userId), userId)
            },
            Sort.by(Sort.Direction.ASC, TransactionRecordEntity_.TX_DATE),
        )
}
