package com.lamprism.stoxio.portfolio.analysis.performance

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * End-of-day holdings market value in the user's display currency.
 *
 * @author RollW
 */
data class PortfolioValuationPoint(
    val date: LocalDate,
    val totalValue: Money,
)
