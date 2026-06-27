package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * One entry in the portfolio P/L calendar: a date (or period start) with the aggregate profit/loss
 * across all holdings.
 *
 * @author RollW
 */
data class PortfolioCalendarEntry(
    val date: LocalDate,
    val profitLoss: Money,
    val percent: Double,
)
