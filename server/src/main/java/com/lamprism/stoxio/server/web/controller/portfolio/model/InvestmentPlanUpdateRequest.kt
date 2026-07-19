package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFrequency
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * Request used to update mutable investment plan rules.
 *
 * @author RollW
 */
data class InvestmentPlanUpdateRequest(
    val amount: BigDecimal,
    val currency: String,
    val frequency: InvestmentPlanFrequency,
    val weekday: Int? = null,
    val dayOfMonth: Int? = null,
    val executionTime: LocalTime,
    val endDate: LocalDate? = null,
) {
    fun money(): Money = Money.of(amount, currency)
}
