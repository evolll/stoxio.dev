package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * User-facing investment plan boundary and read model provider.
 *
 * @author RollW
 */
interface InvestmentPlanProvider {
    fun create(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        endDate: LocalDate?,
    ): InvestmentPlan

    fun get(userId: Long, planId: String): InvestmentPlan

    fun list(userId: Long, instrumentId: InstrumentId? = null): List<InvestmentPlan>

    fun update(
        userId: Long,
        planId: String,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        endDate: LocalDate?,
    ): InvestmentPlan

    fun setStatus(userId: Long, planId: String, status: InvestmentPlanStatus): InvestmentPlan

    fun listExecutions(userId: Long, planId: String, limit: Int = 100): List<InvestmentPlanExecution>

    fun preview(
        instrumentId: InstrumentId,
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        limit: Int = 5,
    ): List<InvestmentPlanPreview>
}
