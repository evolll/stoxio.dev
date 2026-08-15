package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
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
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A short-lived authorization for one provider model request.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_credit_reservation",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_ai_credit_reservation_invocation_sequence",
            columnNames = ["invocation_id", "request_sequence"],
        ),
    ],
    indexes = [
        Index(name = "idx_ai_credit_reservation_expiry", columnList = "state, expires_at"),
    ],
)
class AiCreditReservationEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "invocation_id", nullable = false, length = 64)
    var invocationId: String = ""

    @Column(name = "request_sequence", nullable = false)
    var requestSequence: Int = 0

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16)
    var source: AiCreditInvocationSource = AiCreditInvocationSource.CHAT

    @Column(name = "model_resource_id", nullable = false, length = 64)
    var modelResourceId: String = ""

    @Column(name = "input_credit_micros_per_1k", nullable = false)
    var inputCreditMicrosPer1k: Long = 0L

    @Column(name = "output_credit_micros_per_1k", nullable = false)
    var outputCreditMicrosPer1k: Long = 0L

    @Column(name = "reserved_micros", nullable = false)
    var reservedMicros: Long = 0L

    @Column(name = "refundable_reserved_micros", nullable = false)
    var refundableReservedMicros: Long = 0L

    @Column(name = "actual_input_tokens")
    var actualInputTokens: Long? = null

    @Column(name = "actual_output_tokens")
    var actualOutputTokens: Long? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 16)
    var state: AiCreditReservationState = AiCreditReservationState.HELD

    @Column(name = "expires_at", nullable = false)
    var expiresAt: Instant = Instant.EPOCH

    @Column(name = "settled_at")
    var settledAt: Instant? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AiCreditReservationResourceKind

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
}
