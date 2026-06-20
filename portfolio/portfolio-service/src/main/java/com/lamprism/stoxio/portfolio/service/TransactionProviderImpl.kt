package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.portfolio.TransactionProvider
import com.lamprism.stoxio.portfolio.TransactionRecord
import com.lamprism.stoxio.portfolio.persistence.TransactionRecordRepository
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class TransactionProviderImpl(
    private val transactionRecordRepository: TransactionRecordRepository,
) : TransactionProvider {

    override fun listTransactions(userId: Long): List<TransactionRecord> =
        transactionRecordRepository.findByUser(userId).map { it.toTransactionRecord() }
}
