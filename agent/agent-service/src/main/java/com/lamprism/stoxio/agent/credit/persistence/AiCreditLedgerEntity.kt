package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
import com.lamprism.stoxio.agent.credit.AiCreditLedgerEntryType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Immutable audit record for a net change in one user's AI credit balance.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_credit_ledger",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ai_credit_ledger_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_ai_credit_ledger_operation", columnNames = ["operation_reference"]),
    ],
    indexes = [
        Index(name = "idx_ai_credit_ledger_user_created", columnList = "user_id, created_at, id"),
    ],
)
class AiCreditLedgerEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 32)
    var entryType: AiCreditLedgerEntryType = AiCreditLedgerEntryType.MANUAL_GRANT

    @Column(name = "amount_micros", nullable = false)
    var amountMicros: Long = 0L

    @Column(name = "operation_reference", nullable = false, length = 128, unique = true)
    var operationReference: String = ""

    @Column(name = "description", nullable = false, length = 512)
    var description: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 16)
    var source: AiCreditInvocationSource? = null

    @Column(name = "model_resource_id", length = 64)
    var modelResourceId: String? = null

    @Column(name = "input_credit_micros_per_1k")
    var inputCreditMicrosPer1k: Long? = null

    @Column(name = "output_credit_micros_per_1k")
    var outputCreditMicrosPer1k: Long? = null

    @Column(name = "input_tokens")
    var inputTokens: Long? = null

    @Column(name = "output_tokens")
    var outputTokens: Long? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AiCreditLedgerResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }
}
