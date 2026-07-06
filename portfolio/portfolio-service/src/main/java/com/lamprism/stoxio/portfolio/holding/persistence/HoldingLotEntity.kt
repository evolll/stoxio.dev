package com.lamprism.stoxio.portfolio.holding.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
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
 * Persistent active inventory batch for one user and instrument.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "holding_lot",
    indexes = [
        Index(name = "idx_holding_lot_user", columnList = "user_id"),
        Index(name = "idx_holding_lot_user_instrument", columnList = "user_id,instrument_id"),
        Index(name = "idx_holding_lot_instrument", columnList = "instrument_id"),
    ],
)
class HoldingLotEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Column(name = "acquired_date", nullable = false)
    var acquiredDate: LocalDate = LocalDate.MIN

    @Column(name = "quantity", nullable = false, precision = 20, scale = 6)
    var quantity: BigDecimal = BigDecimal.ZERO

    @Column(name = "cost_price", nullable = false, precision = 20, scale = 6)
    var costPrice: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = DEFAULT_CURRENCY

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = HoldingLotResourceKind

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
    fun toHoldingLot(): HoldingLot = HoldingLot(
        userId = userId,
        instrumentId = InstrumentId.parse(instrumentId),
        acquiredDate = acquiredDate,
        quantity = quantity,
        costPrice = costPrice,
        currency = currency,
    )

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
