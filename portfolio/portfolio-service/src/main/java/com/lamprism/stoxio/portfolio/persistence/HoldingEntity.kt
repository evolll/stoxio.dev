package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.portfolio.Holding
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one virtual buy record (lot). Maps to table holding, indexed on user so a
 * user's book can be loaded cheaply. Quantity and cost use a fixed 19,4 precision to keep paper
 * accounting exact. Selling reduces quantity; lots with zero remaining are skipped in queries.
 *
 * @author RollW
 */
@Entity
@Table(name = "holding", indexes = [Index(name = "idx_holding_user", columnList = "user_id")])
class HoldingEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "symbol", nullable = false, length = 32)
    var symbol: String = ""

    @Column(name = "quantity", nullable = false, precision = 19, scale = 4)
    var quantity: BigDecimal = BigDecimal.ZERO

    @Column(name = "cost_price", nullable = false, precision = 19, scale = 4)
    var costPrice: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = DEFAULT_CURRENCY

    @Column(name = "buy_date", nullable = false)
    var buyDate: LocalDate = LocalDate.now()

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = HoldingResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn

    @PrePersist
    fun onCreate() {
        val now = OffsetDateTime.now()
        createTimeColumn = now
        updateTimeColumn = now
    }

    @PreUpdate
    fun onUpdate() {
        updateTimeColumn = OffsetDateTime.now()
    }

    /**
     * Converts this row to its domain model.
     */
    fun toHolding(): Holding = Holding(
        id = id,
        userId = userId,
        instrumentId = symbol,
        quantity = quantity,
        costPrice = costPrice,
        currency = currency,
        buyDate = buyDate,
    )

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
