package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.springframework.stereotype.Component

/**
 * Validates investment plan rules before they enter persistence or scheduling.
 *
 * @author RollW
 */
@Component
class InvestmentPlanRuleValidator {

    fun validate(
        amount: Money,
        frequency: InvestmentPlanFrequency,
        weekday: Int?,
        dayOfMonth: Int?,
        executionTime: LocalTime,
        startDate: LocalDate,
        endDate: LocalDate?,
    ) {
        if (amount.amount <= BigDecimal.ZERO || amount.currency.isBlank()) {
            reject()
        }
        if (startDate == LocalDate.MIN) {
            reject()
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            reject()
        }
        when (frequency) {
            InvestmentPlanFrequency.DAILY -> {
                if (weekday != null || dayOfMonth != null) {
                    reject()
                }
            }

            InvestmentPlanFrequency.WEEKLY -> {
                if (weekday !in 1..7 || dayOfMonth != null) {
                    reject()
                }
            }

            InvestmentPlanFrequency.MONTHLY -> {
                if (dayOfMonth !in 1..31 || weekday != null) {
                    reject()
                }
            }
        }
    }

    private fun reject(): Nothing {
        throw StoxioException(PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN)
    }
}
