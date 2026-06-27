package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.Holding
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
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

    @Column(name = "instrument_id", nullable = false, length = 32)
    var instrumentId: String = ""

    @Column(name = "quantity", nullable = false, precision = 19, scale = 4)
    var quantity: BigDecimal = BigDecimal.ZERO

    @Column(name = "cost_price", nullable = false, precision = 19, scale = 4)
    var costPrice: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = DEFAULT_CURRENCY

    @Column(name = "buy_date", nullable = false)
    var buyDate: LocalDate = LocalDate.now()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = HoldingResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }

    /**
     * Converts this row to its domain model.
     */
    fun toHolding(): Holding = Holding(
        id = id,
        userId = userId,
        instrumentId = InstrumentId.parse(instrumentId),
        quantity = quantity,
        costPrice = costPrice,
        currency = currency,
        buyDate = buyDate,
    )

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
