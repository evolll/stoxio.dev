package com.lamprism.stoxio.portfolio.analysis.performance

import java.time.LocalDate

/**
 * One display-currency cash flow used by money-weighted return calculation.
 *
 * @author RollW
 */
data class DatedCashFlow(
    val date: LocalDate,
    val amount: Double,
)
