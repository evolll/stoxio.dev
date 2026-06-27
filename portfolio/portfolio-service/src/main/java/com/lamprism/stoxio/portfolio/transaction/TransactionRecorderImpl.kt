package com.lamprism.stoxio.portfolio.transaction

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.transaction.persistence.TransactionRecordEntity
import com.lamprism.stoxio.portfolio.transaction.persistence.TransactionRecordRepository
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Repository-backed transaction journal.
 *
 * @author RollW
 */
@Service
class TransactionRecorderImpl(
    private val transactionRecordRepository: TransactionRecordRepository,
    private val identifierGenerator: IdentifierGenerator,
) : TransactionRecorder {
    override fun record(
        userId: Long,
        instrumentId: InstrumentId,
        type: TransactionType,
        quantity: BigDecimal,
        price: BigDecimal,
        currency: String,
        fxRate: BigDecimal,
        txDate: LocalDate,
    ) {
        val entity = TransactionRecordEntity().apply {
            this.id = identifierGenerator.nextId()
            this.userId = userId
            this.instrumentId = instrumentId.canonical
            this.txType = type
            this.quantity = quantity
            this.price = price
            this.currency = currency
            this.fxRate = fxRate
            this.txDate = txDate
        }
        transactionRecordRepository.save(entity)
    }
}
