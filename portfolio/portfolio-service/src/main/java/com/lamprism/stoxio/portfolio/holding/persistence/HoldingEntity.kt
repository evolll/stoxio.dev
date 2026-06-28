package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.Holding
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent current position snapshot for one user and instrument.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "holding",
    uniqueConstraints = [UniqueConstraint(name = "uk_holding_user_instrument", columnNames = ["user_id", "instrument_id"])],
    indexes = [Index(name = "idx_holding_user", columnList = "user_id")],
)
class HoldingEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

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

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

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
        userId = userId,
        instrumentId = InstrumentId.parse(instrumentId),
        quantity = quantity,
        costPrice = costPrice,
        currency = currency,
    )

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
