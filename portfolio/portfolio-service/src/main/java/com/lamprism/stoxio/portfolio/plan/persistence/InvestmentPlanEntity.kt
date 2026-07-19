package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.plan.InvestmentPlan
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFrequency
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanRuleSnapshot
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanStatus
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
import java.time.LocalDate
import java.time.LocalTime

/**
 * Persistent investment plan configuration.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "investment_plan",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_investment_plan_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_investment_plan_user_status", columnList = "user_id,status,resource_id"),
    ],
)
class InvestmentPlanEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Column(name = "amount", nullable = false, precision = 20, scale = 6)
    var amount: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = DEFAULT_CURRENCY

    @Enumerated(EnumType.STRING)
    @Column(name = "frequency", nullable = false, length = 16)
    var frequency: InvestmentPlanFrequency = InvestmentPlanFrequency.DAILY

    @Column(name = "weekday")
    var weekday: Int? = null

    @Column(name = "day_of_month")
    var dayOfMonth: Int? = null

    @Column(name = "execution_time", nullable = false)
    var executionTime: LocalTime = LocalTime.MIDNIGHT

    @Column(name = "start_date", nullable = false)
    var startDate: LocalDate = LocalDate.MIN

    @Column(name = "end_date")
    var endDate: LocalDate? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: InvestmentPlanStatus = InvestmentPlanStatus.ACTIVE

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind() = InvestmentPlanResourceKind

    fun toRuleSnapshot(): InvestmentPlanRuleSnapshot {
        return InvestmentPlanRuleSnapshot.of(
            instrumentId = InstrumentId.parse(instrumentId),
            amount = Money.of(amount, currency),
            frequency = frequency,
            weekday = weekday,
            dayOfMonth = dayOfMonth,
            executionTime = executionTime,
            startDate = startDate,
            endDate = endDate,
        )
    }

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

    fun toPlan(nextExecutionAt: Instant?, investedAmount: Money): InvestmentPlan {
        return InvestmentPlan(
            id = resourceId,
            userId = userId,
            instrumentId = InstrumentId.parse(instrumentId),
            amount = Money.of(amount, currency),
            frequency = frequency,
            weekday = weekday,
            dayOfMonth = dayOfMonth,
            executionTime = executionTime,
            startDate = startDate,
            endDate = endDate,
            status = status,
            nextExecutionAt = nextExecutionAt,
            investedAmount = investedAmount,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
