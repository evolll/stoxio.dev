package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanExecution
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanExecutionStatus
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFailureReason
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFailureDetails
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanRuleSnapshot
import jakarta.persistence.Column
import jakarta.persistence.Convert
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

/**
 * Persistent materialized occurrence of an investment plan.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "investment_plan_execution",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_investment_plan_execution_plan_scheduled_at",
            columnNames = ["plan_resource_id", "scheduled_at"],
        ),
    ],
    indexes = [
        Index(name = "idx_investment_plan_execution_status_scheduled_at", columnList = "status,scheduled_at"),
        Index(name = "idx_investment_plan_execution_plan_scheduled_at", columnList = "plan_resource_id,scheduled_at"),
    ],
)
class InvestmentPlanExecutionEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "plan_resource_id", nullable = false, length = 64)
    var planResourceId: String = ""

    @Column(name = "scheduled_at", nullable = false)
    var scheduledAt: Instant = Instant.EPOCH

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: InvestmentPlanExecutionStatus = InvestmentPlanExecutionStatus.PENDING

    @Convert(converter = InvestmentPlanRuleSnapshotConverter::class)
    @Column(name = "rule_snapshot", nullable = false, columnDefinition = "text")
    lateinit var ruleSnapshot: InvestmentPlanRuleSnapshot

    @Column(name = "trade_resource_id", length = 64)
    var tradeResourceId: String? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_reason_code", length = 32)
    var failureReason: InvestmentPlanFailureReason? = null

    @Convert(converter = InvestmentPlanFailureDetailsConverter::class)
    @Column(name = "failure_details", columnDefinition = "text")
    var failureDetails: InvestmentPlanFailureDetails? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind() = InvestmentPlanExecutionResourceKind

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

    fun toExecution(): InvestmentPlanExecution {
        return InvestmentPlanExecution(
            id = resourceId,
            planId = planResourceId,
            scheduledAt = scheduledAt,
            status = status,
            ruleSnapshot = ruleSnapshot,
            tradeId = tradeResourceId,
            failureReason = failureReason,
            failureDetails = failureDetails,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
