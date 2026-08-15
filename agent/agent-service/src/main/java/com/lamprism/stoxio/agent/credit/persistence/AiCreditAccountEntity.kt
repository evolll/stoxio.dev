package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Materialized, lockable balance for one user's AI credit account.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_credit_account",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ai_credit_account_user", columnNames = ["user_id"]),
    ],
)
class AiCreditAccountEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "available_micros", nullable = false)
    var availableMicros: Long = 0L

    @Column(name = "reserved_micros", nullable = false)
    var reservedMicros: Long = 0L

    @Column(name = "refundable_available_micros", nullable = false)
    var refundableAvailableMicros: Long = 0L

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AiCreditAccountResourceKind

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
