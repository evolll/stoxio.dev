package com.lamprism.stoxio.portfolio.transaction

import com.lamprism.stoxio.portfolio.transaction.TransactionProvider
import com.lamprism.stoxio.portfolio.transaction.TransactionRecord
import com.lamprism.stoxio.portfolio.transaction.persistence.TransactionRecordRepository
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class TransactionProviderImpl(
    private val transactionRecordRepository: TransactionRecordRepository,
) : TransactionProvider, TransactionLedger {

    override fun listTransactions(userId: Long): List<TransactionRecord> =
        transactionRecordRepository.findByUser(userId).map { it.toTransactionRecord() }

    override fun recordsOf(userId: Long): List<TransactionRecord> {
        return listTransactions(userId)
    }
}
