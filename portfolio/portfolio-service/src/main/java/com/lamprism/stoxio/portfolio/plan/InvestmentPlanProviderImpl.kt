package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionRepository
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionSummary
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

/**
 * Repository-backed investment plan provider.
 *
 * @author RollW
 */
@Service
class InvestmentPlanProviderImpl(
    private val planRepository: InvestmentPlanRepository,
    private val executionRepository: InvestmentPlanExecutionRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val instrumentPolicy: InvestmentPlanInstrumentPolicy,
    private val ruleValidator: InvestmentPlanRuleValidator,
    private val scheduleCalculator: InvestmentPlanScheduleCalculator,
    private val cycleMaterializer: InvestmentPlanCycleMaterializer,
    private val clock: Clock,
    private val transactionTemplate: TransactionTemplate,
) : InvestmentPlanProvider {

    override fun create(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        endDate: LocalDate?,
    ): InvestmentPlan {
        instrumentPolicy.requireSupported(instrumentId)
        validateRule(amount, frequency, weekday, dayOfMonth, executionTime, startDate, endDate)
        requireStartDateIsCurrentOrFuture(instrumentId, startDate)
        val entity = transactionTemplate.execute {
            planRepository.save(
                InvestmentPlanEntity().apply {
                    resourceId = identifierGenerator.nextId()
                    this.userId = userId
                    this.instrumentId = instrumentId.canonical
                    this.amount = amount.amount
                    currency = amount.currency
                    this.frequency = frequency
                    this.weekday = weekday
                    this.dayOfMonth = dayOfMonth
                    this.executionTime = executionTime
                    this.startDate = startDate
                    this.endDate = endDate
                    status = InvestmentPlanStatus.ACTIVE
                },
            )
        }
        return toPlan(entity, InvestmentPlanExecutionSummary.EMPTY)
    }

    override fun get(userId: Long, planId: String): InvestmentPlan {
        val entity = requirePlan(userId, planId)
        return toPlan(entity, executionRepository.summarizeByPlanResourceId(planId))
    }

    override fun list(userId: Long): List<InvestmentPlan> {
        val entities = planRepository.findForUser(userId, PLAN_LIMIT)
        val summaries = executionRepository.summarizeByPlanResourceIds(entities.map { it.resourceId })
        return entities.map { entity ->
            toPlan(entity, summaries[entity.resourceId] ?: InvestmentPlanExecutionSummary.EMPTY)
        }
    }

    override fun update(
        userId: Long,
        planId: String,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        endDate: LocalDate?,
    ): InvestmentPlan {
        val current = requirePlan(userId, planId)
        requireMutable(current.status)
        validateRule(amount, frequency, weekday, dayOfMonth, executionTime, current.startDate, endDate)
        if (!amount.currency.equals(current.currency, ignoreCase = true)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN)
        }
        if (current.status == InvestmentPlanStatus.ACTIVE) {
            cycleMaterializer.materializeUntilCaughtUp(current, clock.instant())
        }
        val updated = transactionTemplate.execute {
            val entity = planRepository.findByResourceIdForUpdate(planId) ?: return@execute null
            if (entity.userId != userId) {
                return@execute null
            }
            requireMutable(entity.status)
            entity.amount = amount.amount
            entity.frequency = frequency
            entity.weekday = weekday
            entity.dayOfMonth = dayOfMonth
            entity.executionTime = executionTime
            entity.endDate = endDate
            planRepository.save(entity)
        } ?: throw StoxioException(PortfolioErrorCode.ERROR_INVESTMENT_PLAN_NOT_FOUND)
        return toPlan(updated, executionRepository.summarizeByPlanResourceId(planId))
    }

    override fun setStatus(userId: Long, planId: String, status: InvestmentPlanStatus): InvestmentPlan {
        val current = requirePlan(userId, planId)
        if (current.status == status) {
            return toPlan(current, executionRepository.summarizeByPlanResourceId(planId))
        }
        validateStatusTransition(current.status, status)
        if (current.status == InvestmentPlanStatus.ACTIVE &&
            (status == InvestmentPlanStatus.PAUSED || status == InvestmentPlanStatus.CANCELED)
        ) {
            cycleMaterializer.materializeUntilCaughtUp(current, clock.instant())
        }
        val updated = transactionTemplate.execute {
            val entity = planRepository.findByResourceIdForUpdate(planId) ?: return@execute null
            if (entity.userId != userId) {
                return@execute null
            }
            validateStatusTransition(entity.status, status)
            entity.status = status
            planRepository.save(entity)
        } ?: throw StoxioException(PortfolioErrorCode.ERROR_INVESTMENT_PLAN_NOT_FOUND)
        return toPlan(updated, executionRepository.summarizeByPlanResourceId(planId))
    }

    override fun listExecutions(userId: Long, planId: String, limit: Int): List<InvestmentPlanExecution> {
        requirePlan(userId, planId)
        return executionRepository.findByPlanResourceId(planId, limit.coerceIn(MIN_LIMIT, HISTORY_LIMIT))
            .map { it.toExecution() }
    }

    override fun preview(
        instrumentId: InstrumentId,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        limit: Int,
    ): List<InvestmentPlanPreview> {
        instrumentPolicy.requireSupported(instrumentId)
        validateRule(amount, frequency, weekday, dayOfMonth, executionTime, startDate, null)
        val now = clock.instant()
        requireStartDateIsCurrentOrFuture(instrumentId, startDate)
        val zone = MarketRegion.of(instrumentId.region).zoneId
        val startBoundary = startDate.atStartOfDay(zone).toInstant()
        val activeFromAt = if (startBoundary.isAfter(now)) startBoundary else now
        val rule = InvestmentPlanRuleSnapshot.of(
            instrumentId = instrumentId,
            amount = amount,
            frequency = frequency,
            weekday = weekday,
            dayOfMonth = dayOfMonth,
            executionTime = executionTime,
            startDate = startDate,
            endDate = null,
        )
        val previewLimit = limit.coerceIn(MIN_LIMIT, PREVIEW_LIMIT)
        val previews = ArrayList<InvestmentPlanPreview>(previewLimit)
        var lastScheduledAt: Instant? = null
        while (previews.size < previewLimit) {
            val scheduledAt = scheduleCalculator.nextOccurrence(rule, activeFromAt, lastScheduledAt) ?: break
            previews.add(InvestmentPlanPreview(scheduledAt))
            lastScheduledAt = scheduledAt
        }
        return previews
    }

    private fun validateRule(
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        endDate: LocalDate?,
    ) {
        ruleValidator.validate(amount, frequency, weekday, dayOfMonth, executionTime, startDate, endDate)
    }

    private fun requireStartDateIsCurrentOrFuture(instrumentId: InstrumentId, startDate: LocalDate) {
        val today = clock.instant().atZone(MarketRegion.of(instrumentId.region).zoneId).toLocalDate()
        if (startDate.isBefore(today)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN)
        }
    }

    private fun requirePlan(userId: Long, planId: String): InvestmentPlanEntity {
        return planRepository.findByResourceIdAndUserId(planId, userId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_INVESTMENT_PLAN_NOT_FOUND)
    }

    private fun requireMutable(status: InvestmentPlanStatus) {
        if (status != InvestmentPlanStatus.ACTIVE && status != InvestmentPlanStatus.PAUSED) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN_STATUS)
        }
    }

    private fun validateStatusTransition(current: InvestmentPlanStatus, requested: InvestmentPlanStatus) {
        val valid = when (requested) {
            InvestmentPlanStatus.ACTIVE -> current == InvestmentPlanStatus.PAUSED
            InvestmentPlanStatus.PAUSED -> current == InvestmentPlanStatus.ACTIVE
            InvestmentPlanStatus.CANCELED -> current == InvestmentPlanStatus.ACTIVE || current == InvestmentPlanStatus.PAUSED
            InvestmentPlanStatus.COMPLETED -> false
        }
        if (!valid) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN_STATUS)
        }
    }

    private fun toPlan(
        entity: InvestmentPlanEntity,
        summary: InvestmentPlanExecutionSummary,
    ): InvestmentPlan {
        val next = if (entity.status == InvestmentPlanStatus.ACTIVE) {
            scheduleCalculator.nextOccurrence(entity.toRuleSnapshot(), entity.updatedAt, summary.latestScheduledAt)
        } else {
            null
        }
        return entity.toPlan(next, Money.of(summary.investedAmount, entity.currency))
    }

    companion object {
        private const val MIN_LIMIT = 1
        private const val PLAN_LIMIT = 500
        private const val HISTORY_LIMIT = 500
        private const val PREVIEW_LIMIT = 5
    }
}
