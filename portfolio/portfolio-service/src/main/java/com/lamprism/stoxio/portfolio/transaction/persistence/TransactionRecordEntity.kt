package com.lamprism.stoxio.portfolio.transaction.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.transaction.TransactionRecord
import com.lamprism.stoxio.portfolio.transaction.TransactionType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Audit log of every portfolio transaction. Immutable once created: new rows are inserted on buy
 * and sell, existing rows are never updated.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "transaction_record",
    indexes = [
        Index(name = "idx_transaction_user_instrument", columnList = "user_id,instrument_id"),
        Index(name = "idx_transaction_date", columnList = "tx_date"),
    ],
)
class TransactionRecordEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 32)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "tx_type", nullable = false, length = 32)
    var txType: TransactionType = TransactionType.BUY

    @Column(name = "quantity", nullable = false, precision = 19, scale = 4)
    var quantity: BigDecimal = BigDecimal.ZERO

    @Column(name = "price", nullable = false, precision = 19, scale = 4)
    var price: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = DEFAULT_CURRENCY

    @Column(name = "fx_rate", nullable = false, precision = 19, scale = 8)
    var fxRate: BigDecimal = BigDecimal.ONE

    @Column(name = "tx_date", nullable = false)
    var txDate: LocalDate = LocalDate.of(1970, 1, 1)

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = TransactionRecordResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }

    /**
     * Maps this row to its domain model.
     */
    fun toTransactionRecord(): TransactionRecord = TransactionRecord(
        id = id,
        userId = userId,
        instrumentId = InstrumentId.parse(instrumentId),
        type = txType,
        quantity = quantity,
        price = price,
        currency = currency,
        fxRate = fxRate,
        txDate = txDate,
        createdAt = createdAt,
    )

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
