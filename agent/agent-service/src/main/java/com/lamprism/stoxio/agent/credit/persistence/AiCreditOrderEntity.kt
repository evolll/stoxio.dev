package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.credit.order.AiCreditOrder
import com.lamprism.stoxio.agent.credit.order.AiCreditOrderStatus
import com.lamprism.stoxio.agent.credit.strategy.AiCreditOfferType
import com.lamprism.stoxio.common.Money
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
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
 * Durable commercial order snapshot for a future payment gateway integration.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_credit_order",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ai_credit_order_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_ai_credit_order_payment_reference", columnNames = ["payment_reference"]),
    ],
    indexes = [
        Index(name = "idx_ai_credit_order_user_created", columnList = "user_id, created_at, id"),
        Index(name = "idx_ai_credit_order_status_created", columnList = "status, created_at, id"),
    ],
)
class AiCreditOrderEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "offer_resource_id", nullable = false, length = 64)
    var offerResourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "offer_type", nullable = false, length = 16)
    var offerType: AiCreditOfferType = AiCreditOfferType.TOP_UP

    @Column(name = "price_amount", nullable = false, precision = 20, scale = 6)
    var priceAmount: BigDecimal = BigDecimal.ZERO

    @Column(name = "price_currency", nullable = false, length = 8)
    var priceCurrency: String = ""

    @Column(name = "granted_micros", nullable = false)
    var grantedMicros: Long = 0L

    @Column(name = "refundable_micros", nullable = false)
    var refundableMicros: Long = 0L

    @Column(name = "refunded_micros", nullable = false)
    var refundedMicros: Long = 0L

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    var status: AiCreditOrderStatus = AiCreditOrderStatus.PENDING_PAYMENT

    @Column(name = "payment_reference", length = 48, unique = true)
    var paymentReference: String? = null

    @Column(name = "paid_at")
    var paidAt: Instant? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AiCreditOrderResourceKind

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

    fun toOrder(): AiCreditOrder = AiCreditOrder(
        resourceId = resourceId,
        userId = userId,
        offerResourceId = offerResourceId,
        offerType = offerType,
        price = Money.of(priceAmount, priceCurrency),
        grantedMicros = grantedMicros,
        refundableMicros = refundableMicros,
        refundedMicros = refundedMicros,
        status = status,
        paymentReference = paymentReference,
        createdAt = createdAt,
        paidAt = paidAt,
        updatedAt = updatedAt,
    )
}
