package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import java.time.LocalTime

/**
 * Versioned rule snapshot captured when an execution is materialized.
 *
 * @author RollW
 */
data class InvestmentPlanRuleSnapshot(
    val schemaVersion: Int,
    val instrumentId: String,
    val amount: Money,
    val frequency: InvestmentPlanFrequency,
    val weekday: Int?,
    val dayOfMonth: Int?,
    val executionTime: LocalTime,
    val startDate: LocalDate,
    val endDate: LocalDate?,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1

        fun of(
            instrumentId: InstrumentId,
            amount: Money,
            frequency: InvestmentPlanFrequency,
            weekday: Int?,
            dayOfMonth: Int?,
            executionTime: LocalTime,
            startDate: LocalDate,
            endDate: LocalDate?,
        ): InvestmentPlanRuleSnapshot {
            return InvestmentPlanRuleSnapshot(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                instrumentId = instrumentId.canonical,
                amount = amount,
                frequency = frequency,
                weekday = weekday,
                dayOfMonth = dayOfMonth,
                executionTime = executionTime,
                startDate = startDate,
                endDate = endDate,
            )
        }
    }
}
