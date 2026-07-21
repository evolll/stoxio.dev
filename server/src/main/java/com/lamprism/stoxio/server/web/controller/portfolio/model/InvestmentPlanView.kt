package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.plan.InvestmentPlan
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * REST view of an investment plan.
 *
 * @author RollW
 */
data class InvestmentPlanView(
    val id: String,
    val instrumentId: String,
    val name: String,
    val amount: Money,
    val frequency: String,
    val weekday: Int?,
    val dayOfMonth: Int?,
    val executionTime: LocalTime,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val status: String,
    val nextExecutionAt: Instant?,
    val investedAmount: Money,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(plan: InvestmentPlan, instrumentName: String? = null): InvestmentPlanView {
            return InvestmentPlanView(
                id = plan.id,
                instrumentId = plan.instrumentId.canonical,
                name = instrumentName?.takeIf {
                    it.isNotBlank() && it != plan.instrumentId.canonical && it != plan.instrumentId.code
                } ?: plan.instrumentId.code,
                amount = plan.amount,
                frequency = plan.frequency.name,
                weekday = plan.weekday,
                dayOfMonth = plan.dayOfMonth,
                executionTime = plan.executionTime,
                startDate = plan.startDate,
                endDate = plan.endDate,
                status = plan.status.name,
                nextExecutionAt = plan.nextExecutionAt,
                investedAmount = plan.investedAmount,
                createdAt = plan.createdAt,
                updatedAt = plan.updatedAt,
            )
        }
    }
}
