package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.portfolio.TransactionType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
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
        Index(name = "idx_transaction_user_symbol", columnList = "user_id,symbol"),
        Index(name = "idx_transaction_date", columnList = "tx_date"),
    ],
)
class TransactionRecordEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "symbol", nullable = false, length = 32)
    var symbol: String = ""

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
    var txDate: LocalDate = LocalDate.now()

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = TransactionRecordResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = createTimeColumn

    @PrePersist
    fun onCreate() {
        createTimeColumn = OffsetDateTime.now()
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
