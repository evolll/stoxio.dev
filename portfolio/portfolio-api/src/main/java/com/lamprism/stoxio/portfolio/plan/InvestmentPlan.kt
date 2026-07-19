package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * User-owned recurring investment plan.
 *
 * @author RollW
 */
data class InvestmentPlan(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val amount: Money,
    val frequency: InvestmentPlanFrequency,
    val weekday: Int?,
    val dayOfMonth: Int?,
    val executionTime: LocalTime,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val status: InvestmentPlanStatus,
    val nextExecutionAt: Instant?,
    val investedAmount: Money,
    val createdAt: Instant,
    val updatedAt: Instant,
)
